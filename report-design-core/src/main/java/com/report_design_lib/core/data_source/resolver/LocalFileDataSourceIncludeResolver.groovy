package com.report_design_lib.core.data_source.resolver

import com.report_design_lib.core.data_source.*
import com.report_design_lib.interfaces.DataSourceConfig
import groovy.json.JsonSlurper
import groovy.xml.XmlSlurper

class LocalFileDataSourceIncludeResolver implements DataSourceIncludeResolver {

    private final File baseDir

    LocalFileDataSourceIncludeResolver(File baseDir = new File('.')) {
        this.baseDir = baseDir
    }

    @Override
    boolean supports(String include) {
        include?.endsWith('.groovy') ||
                include?.endsWith('.json')   ||
                include?.endsWith('.xml')
    }

    @Override
    DataSourceConfig resolve(String include) {
        def file = new File(baseDir, include)
        if (!file.exists()) return null

        if (include.endsWith('.groovy')) return resolveGroovy(file)
        if (include.endsWith('.json'))   return resolveJson(file)
        if (include.endsWith('.xml'))    return resolveJasperAdapter(file)
        null
    }

    // ----- Groovy DSL -----
    private DataSourceConfig resolveGroovy(File file) {
        def result = new GroovyShell().evaluate(file.text)
        if (result instanceof DataSourceConfig) return result
        throw new IllegalStateException("Include '$file' did not return a DataSourceConfig")
    }

    // ----- JSON -----
    private DataSourceConfig resolveJson(File file) {
        def json = new JsonSlurper().parse(file)
        switch (json.provider) {
            case 'sql':
                return new SqlConfig(
                        jdbcUrl: json.jdbcUrl,
                        user: json.user,
                        password: json.password,
                        driver: json.driver
                )
            case 'web':
                return new WebConfig(
                        url: json.url,
                        jsonPath: json.jsonPath
                )
            case 'custom':
                return new CustomConfig(
                        json.providerName as String,
                        json.options as Map<String, Object>
                )
            default:
                throw new IllegalArgumentException("Unknown provider in include: ${json.provider}")
        }
    }

    private DataSourceConfig resolveJasperAdapter(File file) {
        def root = new XmlSlurper(false, false).parse(file)

        // Jasper Data Adapter: корневой элемент — <jdbcDataAdapter>
        if (root.name() == 'jdbcDataAdapter') {
            def info = root.connectionInformation
            return new SqlConfig(
                    jdbcUrl: info.@url.text(),
                    user: info.@username.text(),
                    password: info.@password.text(),
                    driver: info.@driverClassName.text()
            )
        }

        // <customDataAdapter>
        if (root.name() == 'customDataAdapter') {
            return new CustomConfig(
                    root.className.text(),
                    [:]
            )
        }

        // <jsonDataAdapter>
        if (root.name() == 'jsonDataAdapter') {
            return new WebConfig(
                    url: root.@url.text(),
                    jsonPath: root.jsonPath.text() ?: '$.data[*]'
            )
        }

        throw new IllegalArgumentException("Unsupported Jasper adapter: ${file}")
    }
}
