#!/usr/bin/env bash
# export.sh RUN_DIR NAME [recipe]  ->  /home/user/export/NAME_out/model.litertlm  (venv-lt)
set -euo pipefail
SRC=$1; NAME=$2; RECIPE=${3:-dynamic_wi8_afp32}
D=/home/user/export/$NAME; O=/home/user/export/${NAME}_out
rm -rf "$D" "$O"; mkdir -p "$D" "$O"
cp "$SRC"/model.safetensors "$D"/
cp /home/user/ext/tokhf/* "$D"/
python3 - "$SRC" "$D" <<'PY'
import json, sys
src, d = sys.argv[1:3]
c = json.load(open(src + "/config.json")); c["eos_token_id"] = [1, 106]
json.dump(c, open(d + "/config.json", "w"), indent=1)
g = json.load(open("/home/user/export/base/generation_config.json"))
json.dump(g, open(d + "/generation_config.json", "w"), indent=1)
PY
cd /home/user/export
/home/user/venv-lt/bin/litert-torch export_hf "$D" --output_dir="$O" --cache_length=256 --prefill_lengths=64,128 \
  --quantization_recipe="$RECIPE" --bundle_litert_lm=True > "${NAME}_export.log" 2>&1
ls -la "$O"
