#!/bin/bash
# Security and maintenance settings of the Minecraft host (#53). Run as root from the staging folder that
# holds this script and the files next to it:
#   ops.sh check                 shows what is in place; changes nothing
#   ops.sh apply <part|all>      installs a part; the file it replaces is kept once
#   ops.sh undo <part|all>       puts back what was there before
#   ops.sh keep-ssh              keeps the SSH change (without it, SSH goes back after 10 minutes)
# Parts: alerts, backup, watch, logs, firewall, fail2ban, ssh. None of them restarts Minecraft.
# backup and watch send their alerts through "alerts", so that one goes in first and out last.
# "all" ends with ssh. Leave this session open, log in from a second window, then run keep-ssh.
set -euo pipefail
cd "$(dirname "$0")"
[ "$(id -u)" -eq 0 ] || { echo "run as root"; exit 1; }
! grep -lq $'\r' -- * || { echo "these files have Windows line endings: $(grep -l $'\r' -- * | tr '\n' ' ')"; exit 1; }
PARTS="alerts backup watch logs firewall fail2ban ssh"
SAVED=/var/backups/pyundle-ops
SSH_FILE=/etc/ssh/sshd_config.d/10-pyundle.conf
JAIL_FILE=/etc/fail2ban/jail.d/pyundle-sshd.conf
RULE="INPUT -p udp -m udp --dport 19132 -j ACCEPT"

say() { echo "   $1"; }

# Keeps the file that is there now, once. "put_back" restores it, or removes ours if there was none.
keep() {
  local name=${1//\//_}
  mkdir -p "$SAVED"
  if [ -e "$SAVED/$name" ] || [ -e "$SAVED/$name.none" ]; then return 0; fi
  if [ -e "$1" ]; then cp -p "$1" "$SAVED/$name"; else touch "$SAVED/$name.none"; fi
}
put_back() {
  local name=${1//\//_}
  if [ -e "$SAVED/$name" ]; then
    cp -p "$SAVED/$name" "$1.new" && mv -f "$1.new" "$1"
    say "put back $1"
  elif [ -e "$SAVED/$name.none" ]; then
    unlink "$1" 2>/dev/null || true
    say "removed $1"
  fi
  unlink "$SAVED/$name" 2>/dev/null || true
  unlink "$SAVED/$name.none" 2>/dev/null || true
}
# put <source> <target> <mode>: replaced in one step, so a running script keeps its old file
put() {
  keep "$2"
  mkdir -p "$(dirname "$2")"
  install -m "$3" -o root -g root "$1" "$2.new"
  mv -f "$2.new" "$2"
}
same() { cmp -s "$1" "$2" && echo "in place" || { [ -e "$2" ] && echo "DIFFERENT" || echo "MISSING"; }; }

# ---- alerts: what the Discord messages say ----
LIB=/usr/local/lib/pyundle-ops/mc_alert.py
DROP_IN=/etc/systemd/system/minecraft.service.d/notify.conf
ALERT_SCRIPTS="mc-notify mc-stop-notify mc-start-notify mc-backup-notify mc-logwatch"
check_alerts() {
  local name
  for name in $ALERT_SCRIPTS; do say "$name: $(same "$name" "/usr/local/bin/$name")"; done
  say "mc_alert.py: $(same mc_alert.py "$LIB"), start and stop hooks: $(same notify.conf "$DROP_IN"), log watcher: $(systemctl is-active mc-logwatch || true)"
}
apply_alerts() {
  local name
  put mc_alert.py "$LIB" 644
  for name in $ALERT_SCRIPTS; do put "$name" "/usr/local/bin/$name" 755; done
  put mc-start-notify.service /etc/systemd/system/mc-start-notify.service 644
  # The hooks take effect at the next stop and start; the running server is left alone.
  put notify.conf "$DROP_IN" 644
  systemctl daemon-reload
  systemctl restart mc-logwatch
  check_alerts
  if ! /usr/local/bin/mc-notify --strict --level info "🔔 알림 시험"; then
    say "Discord did not take the test message: undoing"
    undo_alerts
    return 1
  fi
}
undo_alerts() {
  local name
  if cmp -s mc-backup /usr/local/bin/mc-backup || cmp -s mc-watch /usr/local/bin/mc-watch; then
    say "backup and watch still use it: undo those first"
    return 1
  fi
  put_back "$DROP_IN"
  put_back /etc/systemd/system/mc-start-notify.service
  for name in $ALERT_SCRIPTS; do put_back "/usr/local/bin/$name"; done
  put_back "$LIB"
  systemctl daemon-reload
  systemctl restart mc-logwatch
}
need_alerts() {
  cmp -s mc_alert.py "$LIB" || { say "apply alerts first"; return 1; }
}

# ---- backup: the backup and off-site scripts ----
check_backup() {
  say "mc-backup: $(same mc-backup /usr/local/bin/mc-backup), mc-offsite: $(same mc-offsite /usr/local/bin/mc-offsite)"
  say "timers: $(systemctl is-active mc-backup.timer mc-offsite.timer | tr '\n' ' ')"
}
apply_backup() {
  need_alerts
  local begun
  begun=$(date +%s)
  put mc-backup /usr/local/bin/mc-backup 755
  put mc-offsite /usr/local/bin/mc-offsite 755
  say "running one backup with the new scripts"
  if ! /usr/local/bin/mc-backup --force; then
    say "the backup failed: putting the old scripts back"
    undo_backup
    return 1
  fi
  [ "$(cat /opt/minecraft/backups/.offsite-ok 2>/dev/null || echo 0)" -ge "$begun" ] || { say "the off-site copy failed (see the Discord alert)"; return 1; }
}
undo_backup() {
  put_back /usr/local/bin/mc-backup
  put_back /usr/local/bin/mc-offsite
}

# ---- watch: disk, TPS and off-site alerts ----
check_watch() {
  say "mc-watch: $(same mc-watch /usr/local/bin/mc-watch), timer: $(systemctl is-active mc-watch.timer || true)"
  [ ! -x /usr/local/bin/mc-watch ] || say "$(/usr/local/bin/mc-watch status)"
}
apply_watch() {
  need_alerts
  put mc-watch /usr/local/bin/mc-watch 755
  put mc-watch.service /etc/systemd/system/mc-watch.service 644
  put mc-watch.timer /etc/systemd/system/mc-watch.timer 644
  systemctl daemon-reload
  systemctl enable --quiet --now mc-watch.timer
  systemctl start mc-watch.service
  check_watch
}
undo_watch() {
  systemctl disable --quiet --now mc-watch.timer 2>/dev/null || true
  put_back /etc/systemd/system/mc-watch.timer
  put_back /etc/systemd/system/mc-watch.service
  put_back /usr/local/bin/mc-watch
  systemctl daemon-reload
}

# ---- logs: journal size, server logs, CoreProtect records ----
check_logs() {
  say "journal limit: $(same journald.conf /etc/systemd/journald.conf.d/pyundle.conf), $(journalctl --disk-usage 2>/dev/null)"
  say "server logs, 30 days: $(same tmpfiles-minecraft-logs.conf /etc/tmpfiles.d/minecraft-logs.conf)"
  say "CoreProtect, 90 days: timer $(systemctl is-active mc-coreprotect-purge.timer || true)"
}
apply_logs() {
  put journald.conf /etc/systemd/journald.conf.d/pyundle.conf 644
  systemctl restart systemd-journald
  put tmpfiles-minecraft-logs.conf /etc/tmpfiles.d/minecraft-logs.conf 644
  systemd-tmpfiles --dry-run --clean /etc/tmpfiles.d/minecraft-logs.conf
  put mc-coreprotect-purge.service /etc/systemd/system/mc-coreprotect-purge.service 644
  put mc-coreprotect-purge.timer /etc/systemd/system/mc-coreprotect-purge.timer 644
  systemctl daemon-reload
  systemctl enable --quiet --now mc-coreprotect-purge.timer
  check_logs
}
undo_logs() {
  systemctl disable --quiet --now mc-coreprotect-purge.timer 2>/dev/null || true
  put_back /etc/systemd/system/mc-coreprotect-purge.timer
  put_back /etc/systemd/system/mc-coreprotect-purge.service
  put_back /etc/tmpfiles.d/minecraft-logs.conf
  put_back /etc/systemd/journald.conf.d/pyundle.conf
  systemctl daemon-reload
  systemctl restart systemd-journald
}

# ---- firewall: the leftover Bedrock port ----
check_firewall() {
  local live=closed saved=closed
  # shellcheck disable=SC2086
  if iptables -C $RULE 2>/dev/null; then live=OPEN; fi
  if grep -qxF -- "-A $RULE" /etc/iptables/rules.v4; then saved=OPEN; fi
  say "UDP 19132: now $live, after a reboot $saved"
}
apply_firewall() {
  # Only the one line leaves the saved file; saving the live rules could store temporary ones.
  keep /etc/iptables/rules.v4
  grep -vxF -- "-A $RULE" /etc/iptables/rules.v4 > /etc/iptables/rules.v4.new
  iptables-restore --test < /etc/iptables/rules.v4.new
  chmod --reference=/etc/iptables/rules.v4 /etc/iptables/rules.v4.new
  mv -f /etc/iptables/rules.v4.new /etc/iptables/rules.v4
  # shellcheck disable=SC2086
  while iptables -C $RULE 2>/dev/null; do iptables -D $RULE; done
  check_firewall
}
undo_firewall() {
  local file=/etc/iptables/rules.v4
  [ -e "$SAVED/${file//\//_}" ] || return 0
  put_back "$file"
  # shellcheck disable=SC2086
  iptables -C $RULE 2>/dev/null || iptables -I $RULE
  check_firewall
}

# ---- fail2ban: blocks addresses that keep guessing SSH logins ----
check_fail2ban() {
  if ! command -v fail2ban-client >/dev/null; then say "fail2ban: not installed"; return 0; fi
  say "fail2ban: $(systemctl is-active fail2ban || true), jail file: $([ -e "$JAIL_FILE" ] && echo "in place" || echo MISSING)"
  fail2ban-client status sshd 2>/dev/null | grep -E 'Currently (failed|banned)' | sed 's/^[ |`-]*/   /' || true
}
apply_fail2ban() {
  local admin=${SSH_CONNECTION:-}
  admin=${admin%% *}
  [ -n "$admin" ] || say "the address of this session is unknown (run with: sudo --preserve-env=SSH_CONNECTION)"
  keep "$JAIL_FILE"
  mkdir -p "$(dirname "$JAIL_FILE")"
  sed "s/@ADMIN@/$admin/" fail2ban-sshd.conf > "$JAIL_FILE"
  chmod 600 "$JAIL_FILE"
  if ! command -v fail2ban-client >/dev/null; then
    # needrestart must not restart other services after the install
    NEEDRESTART_SUSPEND=1 DEBIAN_FRONTEND=noninteractive apt-get -o DPkg::Lock::Timeout=120 install -y -q --no-install-recommends fail2ban python3-systemd >/dev/null
  fi
  if ! fail2ban-client -t >/dev/null; then
    say "fail2ban rejects the settings: undoing"
    undo_fail2ban
    return 1
  fi
  systemctl enable --quiet fail2ban
  systemctl restart fail2ban
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    if fail2ban-client status sshd >/dev/null 2>&1; then break; fi
    sleep 1
  done
  fail2ban-client status sshd >/dev/null
  check_fail2ban
  # The filter must know this sshd's log lines, or nothing is ever blocked.
  local lines
  lines=$(mktemp)
  journalctl -u ssh --since "-3 hours" --no-pager -o short > "$lines"
  say "log lines of the last 3 hours that count as failures: $(fail2ban-regex "$lines" sshd 2>/dev/null | grep -oE '[0-9]+ matched' | head -n 1)"
  unlink "$lines"
}
undo_fail2ban() {
  # Stopping it lifts every block. The package stays installed.
  systemctl disable --quiet --now fail2ban 2>/dev/null || true
  put_back "$JAIL_FILE"
}

# ---- ssh: no root login ----
check_ssh() {
  say "$(sshd -T | grep -E '^(permitrootlogin|passwordauthentication|kbdinteractiveauthentication|pubkeyauthentication) ' | tr '\n' ',' | sed 's/,$//; s/,/, /g')"
  if systemctl is-active --quiet pyundle-ssh-undo.timer; then say "waiting for keep-ssh"; fi
}
apply_ssh() {
  # The owner logs in with a key as a normal user; without one this would lock everybody out.
  grep -qE '(ssh-(rsa|ed25519)|ecdsa-sha2|sk-)' /home/ubuntu/.ssh/authorized_keys || { say "no key for the normal user: stopping"; return 1; }
  put sshd.conf "$SSH_FILE" 644
  if ! sshd -t; then
    say "sshd rejects the settings: undoing"
    put_back "$SSH_FILE"
    return 1
  fi
  # not grep -q: it ends early, sshd then dies of SIGPIPE and pipefail reports that as a failure
  if ! sshd -T | grep -x 'permitrootlogin no' > /dev/null; then
    say "another file overrides the setting: undoing"
    put_back "$SSH_FILE"
    return 1
  fi
  # Goes back by itself unless keep-ssh is run from a login that still works.
  systemctl stop pyundle-ssh-undo.timer 2>/dev/null || true
  systemd-run --quiet --collect --on-active=10min --unit=pyundle-ssh-undo /bin/bash "$(readlink -f "$0")" undo ssh
  systemctl reload ssh
  check_ssh
  say "now log in from a second window and run there: sudo bash $(readlink -f "$0") keep-ssh"
}
undo_ssh() {
  systemctl stop pyundle-ssh-undo.timer 2>/dev/null || true
  put_back "$SSH_FILE"
  sshd -t
  systemctl reload ssh
  check_ssh
}

each() {
  local verb=$1 want=$2 part order=$PARTS
  case " $PARTS all " in *" $want "*) ;; *) echo "unknown part: $want"; exit 2 ;; esac
  if [ "$verb" = "undo" ]; then order=$(tr ' ' '\n' <<<"$PARTS" | tac); fi
  for part in $order; do
    if [ "$want" = "all" ] || [ "$want" = "$part" ]; then
      echo "== $verb $part"
      "${verb}_$part"
    fi
  done
}

case "${1:-}" in
  check) each check "${2:-all}" ;;
  apply|undo) each "$1" "${2:?part or all}" ;;
  keep-ssh) systemctl stop pyundle-ssh-undo.timer 2>/dev/null || true; check_ssh; echo "SSH change kept" ;;
  *) sed -n '2,10p' "$0"; exit 2 ;;
esac
