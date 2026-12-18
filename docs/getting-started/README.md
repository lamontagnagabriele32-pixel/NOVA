# Getting started

[Install JDK 17 and stage the CLI](../../INSTALLATION.md). Then use an empty working directory:

~~~text
nova create ExampleMod
cd ExampleMod
nova validate
nova build
nova test
nova runClient
~~~

Validation prints the load order, the build prints its source ZIP path, and the tests report loader startup and teardown. The game command starts the offline development client for Minecraft 1.20.1. See [your first mod](first-mod.md) or the [Italian guide](README.it.md).
