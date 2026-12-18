# NOVA

[Rapporto tecnico](docs/FINAL_ENGINEERING_REPORT.md) · [Mappa dei componenti](docs/PROJECT_FILE_MAP.md) · [Guida MDK](docs/developers/MDK.md) · [Studio Rust](nova-studio-rust/README.md)

Il kit di sviluppo si genera dai sorgenti. Verifica lo SHA-256 prima di estrarlo, aggiungi la cartella bin al PATH e usa `nova doctor --verify-mdk`. La versione 0.1.0 è sperimentale.

**Loader indipendente per Minecraft: Java Edition.**

Crea. Estendi. Esplora.

[English](README.md) · [Guida introduttiva](docs/getting-started/README.it.md) · [Indice](docs/index.md)

NOVA vuole creare un proprio ecosistema di mod. Il loader legge i manifest dei progetti, controlla l’ordine delle dipendenze e inizializza le mod prima di avviare Minecraft. Il linguaggio Nova e gli strumenti di sviluppo sono a supporto del loader.

**In sviluppo.** Il percorso di valutazione riguarda il client offline di Minecraft 1.20.1 con Java 17. Si parte dal sorgente. Il supporto ufficiale di Modrinth e CurseForge non è confermato.

- Per iniziare, segui la [guida in italiano](docs/getting-started/README.it.md).
- Per creare una mod, parti dagli [esempi](MODDING_GUIDE.md).
- Per contribuire, leggi le [regole del progetto](CONTRIBUTING.md).

NOVA è un progetto indipendente da Mojang Studios e Microsoft. Il repository include la [licenza MIT](LICENSE).
