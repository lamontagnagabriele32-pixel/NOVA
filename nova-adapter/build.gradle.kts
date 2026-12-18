plugins {
    id("java-library")
}

dependencies {
    api(project(":nova-api"))
    api(project(":nova-protocol"))
    implementation("org.ow2.asm:asm:9.7")
    implementation("org.ow2.asm:asm-commons:9.7")
    implementation("org.ow2.asm:asm-analysis:9.7")
    implementation("org.ow2.asm:asm-tree:9.7")
    implementation("org.ow2.asm:asm-util:9.7")
}

tasks.jar {
    manifest {
        attributes(
            "Premain-Class" to "dev.nova.adapter.agent.NovaAgent",
            "Agent-Class" to "dev.nova.adapter.agent.NovaAgent",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true"
        )
    }
}
