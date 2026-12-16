#!/bin/bash
# Builds the wiki and replaces the files on the host. The previous copy stays as
# /var/www/pyundle-wiki.prev-<time>. Usage: wiki/deploy.sh <ssh-host> [ssh options...]
set -euo pipefail
cd "$(dirname "$0")"
HOST=${1:?ssh host}
shift
pnpm build
TGZ=$(mktemp -t pyundle-wiki.XXXXXX.tgz)
tar czf "$TGZ" -C docs/.vitepress/dist .
scp -q "$@" "$TGZ" "$HOST:/tmp/wiki-dist.tgz"
ssh "$@" "$HOST" 'set -e; S=$(date +%Y%m%d-%H%M%S); sudo rm -rf /var/www/pyundle-wiki.new; sudo mkdir -p /var/www/pyundle-wiki.new
  sudo tar xzf /tmp/wiki-dist.tgz -C /var/www/pyundle-wiki.new; sudo chown -R root:root /var/www/pyundle-wiki.new
  sudo chmod -R u=rwX,go=rX /var/www/pyundle-wiki.new; sudo mv /var/www/pyundle-wiki /var/www/pyundle-wiki.prev-$S
  sudo mv /var/www/pyundle-wiki.new /var/www/pyundle-wiki; echo deployed'
rm -f "$TGZ"
