// Test task inputs outside the compile and resource classpaths.
tasks.withType<Test>().configureEach {
    // Payload limit tests hold several 64 MiB buffers: default heap too small.
    maxHeapSize = "1g"
    // Sources read as files by guard tests, other variants' included.
    inputs.dir("src").withPropertyName("projectSources").withPathSensitivity(PathSensitivity.RELATIVE)
    // Baseline recording switch.
    inputs.property("updateBaselines", providers.environmentVariable("UPDATE_BASELINES").orElse(""))
}
