package com.report_design_lib.core.data_source

import com.report_design_lib.interfaces.DataSourceConfig

interface DataSourceIncludeResolver {
    boolean supports(String include)

    DataSourceConfig resolve(String include)
}