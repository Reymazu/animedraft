# Draft Char (mod Fabric, client)

Butuh plugin AnimeDraft di server Paper. Minecraft 26.1 - 26.4, Java 25.

## Build
Push ke GitHub, lalu ambil jar dari tab Actions (satu jar per versi).

## Isi
- `src/main/java/animedraft/` : kode mod
  - `DraftClient`, `DraftPayload`, `State` : komunikasi dengan plugin
  - `DraftScreen`, `Anim` : layar draft dan animasinya
  - `BattleScreen`, `FxArt` : HUD battle dan efek jurus
- `src/main/resources/assets/animedraft/sounds/` : file suara (.ogg)
- `port.py` : nyesuaiin kode (basis 26.3) ke versi lain, dan bikin `sounds.json`
- `fxart.py` : bikin tekstur dan model efek waktu build (dipanggil `port.py`)

Catatan: `port.py` mengubah file di `src` waktu build di GitHub. Kalau build di komputer sendiri,
jalanin di salinan folder ini: `python3 port.py 26.3` setelah `./gradlew help`.
