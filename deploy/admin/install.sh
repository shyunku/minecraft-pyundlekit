#!/bin/bash
# Installs or updates the admin page on the Minecraft host. Run as root from the
# staging folder that holds this script, the files next to it and the built files:
#   pyundle-admin.mjs, frontend/ (built page), AchievementDefs.java, AchievementIcons.java,
#   achievement.md
#   and pyundle-icons/ (the client mod's own achievement textures).
# Safe to run again. It never prints secrets.
set -euo pipefail
cd "$(dirname "$0")"
[ "$(id -u)" -eq 0 ] || { echo "run as root"; exit 1; }
STAMP=$(date +%Y%m%d-%H%M%S)
MC_VERSION=26.3

echo "== packages"
DEBIAN_FRONTEND=noninteractive apt-get -o DPkg::Lock::Timeout=120 install -y -q nodejs caddy >/dev/null

echo "== user and folders"
id pyundle-admin >/dev/null 2>&1 \
  || useradd --system --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin pyundle-admin
install -d -m 755 -o root -g root /opt/pyundle-admin
install -d -m 750 -o pyundle-admin -g pyundle-admin /var/lib/pyundle-admin
install -d -m 700 -o root -g root /etc/pyundle-admin

echo "== app files"
install -m 644 pyundle-admin.mjs /opt/pyundle-admin/pyundle-admin.mjs
install -m 644 AchievementDefs.java /opt/pyundle-admin/AchievementDefs.java
install -m 644 AchievementIcons.java /opt/pyundle-admin/AchievementIcons.java
install -m 644 achievement.md /opt/pyundle-admin/achievement.md
cp -r frontend "/opt/pyundle-admin/frontend.$STAMP"
chmod -R u=rwX,go=rX "/opt/pyundle-admin/frontend.$STAMP"
if [ -d /opt/pyundle-admin/frontend ]; then
  mv /opt/pyundle-admin/frontend "/opt/pyundle-admin/frontend.prev-$STAMP"
fi
mv "/opt/pyundle-admin/frontend.$STAMP" /opt/pyundle-admin/frontend

echo "== environment (/etc/pyundle-admin/env, root 600)"
ENV=/etc/pyundle-admin/env
if [ ! -f "$ENV" ]; then
  RCON_PW=$(sed -n 's/^rcon\.password=//p' /opt/minecraft/server/server.properties)
  RCON_PORT=$(sed -n 's/^rcon\.port=//p' /opt/minecraft/server/server.properties)
  (
    umask 077
    {
      echo "HOST=127.0.0.1"
      echo "PORT=19135"
      echo "NODE_ENV=production"
      echo "COOKIE_SECURE=true"
      echo "DB_PATH=/var/lib/pyundle-admin/pyundle.sqlite3"
      echo "MINECRAFT_DATA_PATH=/opt/minecraft/server"
      echo "ACHIEVEMENT_DEFS_PATH=/opt/pyundle-admin/AchievementDefs.java"
      echo "RCON_HOST=127.0.0.1"
      echo "RCON_PORT=${RCON_PORT:-25575}"
      echo "RCON_PASSWORD=${RCON_PW}"
      echo "ADMIN_JWT_SECRET=$(openssl rand -hex 32)"
      echo "ADMIN_PASSWORD_HASH="
    } > "$ENV"
  )
  unset RCON_PW
  chmod 600 "$ENV"
  echo "   created; set the password with: sudo pyundle-admin-passwd"
else
  echo "   kept existing"
fi
for line in "ACHIEVEMENT_ICONS_PATH=/opt/pyundle-admin/AchievementIcons.java" "MC_ASSETS_PATH=/opt/pyundle-admin/mc"; do
  grep -q "^${line%%=*}=" "$ENV" || echo "$line" >> "$ENV"
done

echo "== achievement icons (vanilla textures from the official $MC_VERSION client, kept out of git)"
install -m 755 -o root -g root mc-extract-icons /usr/local/bin/mc-extract-icons
/usr/local/bin/mc-extract-icons "$MC_VERSION" /opt/pyundle-admin/mc
install -d -m 755 /opt/pyundle-admin/mc/pyundle
install -m 644 pyundle-icons/*.png /opt/pyundle-admin/mc/pyundle/
chmod -R u=rwX,go=rX /opt/pyundle-admin/mc

echo "== backup helpers and sudoers"
install -m 755 -o root -g root mc-backup-list /usr/local/bin/mc-backup-list
install -m 755 -o root -g root mc-backup-delete /usr/local/bin/mc-backup-delete
install -m 755 -o root -g root mc-login-alert /usr/local/bin/mc-login-alert
[ -f /usr/local/lib/pyundle-ops/mc_alert.py ] || echo "NOTE: the login alert needs deploy/ops (ops.sh apply alerts)"
install -m 755 -o root -g root pyundle-admin-passwd /usr/local/sbin/pyundle-admin-passwd
install -m 644 mc-backup-now.service /etc/systemd/system/mc-backup-now.service
install -m 440 -o root -g root pyundle-admin.sudoers "/etc/sudoers.d/.pyundle-admin.check"
visudo -cf "/etc/sudoers.d/.pyundle-admin.check" >/dev/null
mv "/etc/sudoers.d/.pyundle-admin.check" /etc/sudoers.d/pyundle-admin

echo "== service"
install -m 644 pyundle-admin.service /etc/systemd/system/pyundle-admin.service
systemctl daemon-reload
systemctl enable --quiet pyundle-admin
systemctl restart pyundle-admin

echo "== caddy"
[ -f /etc/caddy/Caddyfile.orig ] || cp /etc/caddy/Caddyfile /etc/caddy/Caddyfile.orig
install -m 644 Caddyfile /etc/caddy/Caddyfile
caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile >/dev/null 2>&1
systemctl enable --quiet caddy
systemctl reload caddy || systemctl restart caddy

echo "== firewall (tcp 80, 443)"
for port in 80 443; do
  iptables -C INPUT -p tcp -m state --state NEW -m tcp --dport "$port" -j ACCEPT 2>/dev/null \
    || iptables -I INPUT 1 -p tcp -m state --state NEW -m tcp --dport "$port" -j ACCEPT
done
netfilter-persistent save >/dev/null 2>&1

echo "done"
