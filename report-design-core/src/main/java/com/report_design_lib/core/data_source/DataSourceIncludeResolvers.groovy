package com.report_design_lib.core.data_source

import com.report_design_lib.interfaces.DataSourceConfig

class DataSourceIncludeResolvers {

    private static final List<DataSourceIncludeResolver> explicit = []

    /** Для тестов и явной регистрации без ServiceLoader. */
    static void register(DataSourceIncludeResolver r) {
        explicit << r
    }

    static void clear() {
        explicit.clear()
    }

    /**
     * Резолвит include через явно зарегистрированные и ServiceLoader-провайдеры.
     *
     * @throws IllegalStateException если ни один провайдер не смог разрешить
     */
    static DataSourceConfig resolve(String include) {
        if (!include) {
            throw new IllegalStateException("DataSource include is null or empty")
        }

        def all = explicit + ServiceLoader.load(DataSourceIncludeResolver).toList()
        for (DataSourceIncludeResolver p : all) {
            if (p.supports(include)) {
                def cfg = p.resolve(include)
                if (cfg != null) return cfg
            }
        }
        throw new IllegalStateException("Cannot resolve dataSource include: '$include'")
    }
}
