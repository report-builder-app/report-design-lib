package com.report_design_lib.interfaces;

public interface DataSourceConfig {
    /** Ссылка на внешний ресурс с описанием источника (аналог data adapter). */
    String getInclude();

    void setInclude(String include);

    String getProviderName();
}
