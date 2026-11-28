package com.report_design_lib.core.data_source

import com.report_design_lib.interfaces.DataSourceConfig

class CustomConfig implements DataSourceConfig {
    String include
    String providerName
    Map<String, Object> options = [:]

    CustomConfig() { }
    CustomConfig(String providerName) { this.providerName = providerName }
    CustomConfig(String providerName, Map<String, Object> options) {
        this.providerName = providerName
        this.options = options ?: [:]
    }

    String getProviderName() { providerName }
    String getInclude()      { include }
    void setInclude(String v){ include = v }
}
