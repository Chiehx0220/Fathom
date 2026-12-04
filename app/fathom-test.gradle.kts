// Test task inputs outside the compile and resource classpaths.
tasks.withType<Test>().configureEach {
    // Sources read as files by guard tests, other variants' included.
    inputs.dir("src").withPropertyName("projectSources").withPathSensitivity(PathSensitivity.RELATIVE)
    // Baseline recording switch.
    inputs.property("updateBaselines", providers.environmentVariable("UPDATE_BASELINES").orElse(""))
}
