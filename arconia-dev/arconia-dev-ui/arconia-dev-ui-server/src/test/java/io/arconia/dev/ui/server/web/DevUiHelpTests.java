package io.arconia.dev.ui.server.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiHelp}.
 */
class DevUiHelpTests {

    @Test
    void bugReportOpensTheFormWithTheVersionsFilledIn() {
        assertThat(DevUiHelp.bugReport("0.33.0", "25.0.1+8-LTS")).isEqualTo(
                "https://github.com/arconia-io/arconia/issues/new?template=00-bug-report.yml&title=%5BDev%20UI%5D%20"
                        + "&java-version=25.0.1%2B8-LTS&arconia-version=0.33.0");
    }

    @Test
    void bugReportLeavesTheVersionOfArconiaToTheDeveloperWhenItIsNotKnown() {
        assertThat(DevUiHelp.bugReport(null, "25")).isEqualTo(
                "https://github.com/arconia-io/arconia/issues/new?template=00-bug-report.yml&title=%5BDev%20UI%5D%20&java-version=25");
    }

    @Test
    void featureRequestOpensItsForm() {
        assertThat(DevUiHelp.featureRequest()).isEqualTo(
                "https://github.com/arconia-io/arconia/issues/new?template=90-feature-request.yml&title=%5BDev%20UI%5D%20");
    }

}
