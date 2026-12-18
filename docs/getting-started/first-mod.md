# Your first NOVA mod

[Install the CLI](../../INSTALLATION.md) and run `nova create ExampleMod`. Open the new manifest and change the startup message in `src/main.nova`. Run `nova validate`, `nova build` and `nova test` inside the project. Start the client with `nova runClient` and check launcher output for your startup message.

Follow the [modding guide](../../MODDING_GUIDE.md) for project layout, dependencies and source packaging. The [checked-in Hello World example](../../examples/hello-world/README.md) uses the same startup mechanism.
