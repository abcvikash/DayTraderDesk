#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
# Optional zero-APK CLI runner directly inside Termux on an Android phone or tablet
pkg update -y && pkg install -y python git
mkdir -p ~/daytrader-workspace && cd ~/daytrader-workspace
if [ ! -d day-trader-skill ]; then
    git clone https://github.com/Jakeschincariol/day-trader-skill.git
    (cd day-trader-skill && git checkout 3d0f4ef)
fi
mkdir -p trader
cp -n day-trader-skill/trader-budget/config.example.json trader/config.json 2>/dev/null || true
echo "Pinned commit 3d0f4ef ready! Running offline test suite..."
(cd day-trader-skill && python3 -m unittest discover -s tests)
