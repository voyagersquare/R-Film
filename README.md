# R-Film

Minimalistička Android aplikacija za analognu fotografiju s fokusom na vjernu emulaciju **Kodak Tri-X 400 (400TX)** crno-bijelog filma.

## Značajke (v0.1 — Kodak Tri-X 400)
- **Live viewfinder u stvarnom vremenu (OpenGL ES 3.0)** — 60fps prikaz kroz kalibrirani Kodak Tri-X 400 shader.
- **16-bitni linearni RAW (`RAW_SENSOR`) pipeline** — na uređajima s Camera2 RAW podrškom (npr. Xiaomi 17T Pro) fotografije se razvijaju direktno iz sirovih 16-bitnih Bayer podataka na GPU-u bez AI HDR-a i digitalnog izoštravanja (s automatskim fallbackom na čisti JPEG ako uređaj nema RAW).
- **Kalibracija prema Kodak F-4017 datasheetu i 35mm referencama**:
  - Pankromatska spektralna osjetljivost (povišena osjetljivost na plavu/ljubičastu, prirodnije tamniji crveni/tonovi kože).
  - H&D karakteristična krivulja tona (duboke crne s blagim ugljenim *toe* pragom, izražen kontrast srednjih tonova i mekan *shoulder* roll-off visokih svjetala).
  - Dvostruko skalirano organsko zrno kubičnih kristala srebrovog halida (RMS 17) ovisno o svjetlini tona.
  - Suptilna monokromatska halacija/bloom oko jakih izvora svjetla i očuvana rubna oštrina (*acutance*).
- **Kontrole ekspozicije kao na analognom aparatu**:
  - `AUTO` s EV kompenzacijom (`-2.0` do `+2.0 EV` u koracima `1/3 EV`) i `AE-L` zaključavanjem ekspozicije.
  - `M` ručni način s klasičnim 35mm **ISO** i **Shutter** koracima + relativnim svjetlomjerom.
  - Dodir za fokus i mjerenje svjetla (tap-to-focus), omjer kadra `3:2` / `4:3`, mreža trećina i okidanje fizičkim tipkama glasnoće.

## Kompajliranje
```bash
./gradlew testDebugUnitTest assembleDebug
```
Generirani APK nalazi se na:
`app/build/outputs/apk/debug/app-debug.apk`