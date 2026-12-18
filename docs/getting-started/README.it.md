# Inizia con NOVA

Installa JDK 17 e prepara la CLI seguendo la [guida all’installazione](../../INSTALLATION.md). In una cartella di lavoro:

~~~text
nova create ExampleMod
cd ExampleMod
nova validate
nova build
nova test
nova runClient
~~~

La verifica mostra l’ordine di caricamento. La compilazione genera uno ZIP con il sorgente in `build/nova/artifacts`. Il comando `runClient` avvia il client di sviluppo offline di Minecraft 1.20.1. Serve una licenza di Minecraft: Java Edition.

[Introduzione italiana](../../README.it.md) · [Guida inglese](README.md)
