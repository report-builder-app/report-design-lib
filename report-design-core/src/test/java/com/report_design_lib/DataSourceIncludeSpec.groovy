package com.report_design_lib

import com.report_design_lib.core.data_source.CollectionReportDataSource
import com.report_design_lib.core.data_source.CustomConfig
import com.report_design_lib.core.data_source.DataSourceIncludeResolver
import com.report_design_lib.core.data_source.DataSourceIncludeResolvers
import com.report_design_lib.core.data_source.DataSourceRegistry
import com.report_design_lib.core.data_source.SqlConfig
import com.report_design_lib.core.data_source.resolver.LocalFileDataSourceIncludeResolver
import com.report_design_lib.core.elements.SubreportElement
import com.report_design_lib.interfaces.DataSourceProvider
import com.report_design_lib.interfaces.ReportDataSource
import spock.lang.Specification

class DataSourceIncludeSpec  extends Specification {
    static class TestSqlProvider implements DataSourceProvider<SqlConfig> {
        String getName() { 'sql' }
        Class<SqlConfig> getConfigType() { SqlConfig }

        ReportDataSource create(SqlConfig cfg, Map params) {
            new CollectionReportDataSource([[ok: true]])
        }
    }

    def setup() {
        DataSourceIncludeResolvers.clear()
        DataSourceRegistry.clear()
    }

    def cleanup() {
        DataSourceIncludeResolvers.clear()
        DataSourceRegistry.clear()
    }

    // ------------------------------------------------------------------
    // 1. JSON
    // ------------------------------------------------------------------
    def "include резолвится через LocalFileDataSourceIncludeResolver (JSON)"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'db.json').text =
                '{"provider":"sql","jdbcUrl":"jdbc:h2:mem:test","user":"sa","password":""}'

        def cfg = new CustomConfig()
        cfg.include = 'db.json'

        when:
        def resolved = new LocalFileDataSourceIncludeResolver(tmp).resolve('db.json')

        then:
        resolved instanceof SqlConfig
        (resolved as SqlConfig).jdbcUrl == 'jdbc:h2:mem:test'
        (resolved as SqlConfig).user == 'sa'
        (resolved as SqlConfig).password == ''
    }

    // ------------------------------------------------------------------
    // 2. Jasper XML adapter
    // ------------------------------------------------------------------
    def "include с Jasper XML adapter"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'adapter.xml').text = '''<?xml version="1.0" encoding="UTF-8"?>
<jdbcDataAdapter class="net.sf.jasperreports.data.jdbc.JdbcDataAdapterImpl">
    <connectionInformation url="jdbc:postgresql://localhost:5432/mydb"
                           username="report_user"
                           password="secret"
                           driverClassName="org.postgresql.Driver"/>
</jdbcDataAdapter>'''

        when:
        def cfg = new LocalFileDataSourceIncludeResolver(tmp).resolve('adapter.xml')

        then:
        cfg instanceof SqlConfig
        (cfg as SqlConfig).jdbcUrl == 'jdbc:postgresql://localhost:5432/mydb'
        (cfg as SqlConfig).user == 'report_user'
        (cfg as SqlConfig).password == 'secret'
        (cfg as SqlConfig).driver == 'org.postgresql.Driver'
    }

    // ------------------------------------------------------------------
    // 3. Groovy DSL
    // ------------------------------------------------------------------
    def "include резолвится из .groovy-файла"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'db.groovy').text = '''
            import com.report_design_lib.core.data_source.SqlConfig

            new SqlConfig(
                jdbcUrl: "jdbc:h2:mem:groovy",
                user: "groovy_user",
                password: "groovy_pwd"
            )
        '''

        when:
        def cfg = new LocalFileDataSourceIncludeResolver(tmp).resolve('db.groovy')

        then:
        cfg instanceof SqlConfig
        (cfg as SqlConfig).jdbcUrl == 'jdbc:h2:mem:groovy'
        (cfg as SqlConfig).user == 'groovy_user'
    }

    // ------------------------------------------------------------------
    // 4. supports()
    // ------------------------------------------------------------------
    def "LocalFileDataSourceIncludeResolver поддерживает .groovy/.json/.xml"() {
        given:
        def resolver = new LocalFileDataSourceIncludeResolver()

        expect:
        resolver.supports('db.groovy')
        resolver.supports('db.json')
        resolver.supports('adapter.xml')
        !resolver.supports('db.yaml')
        !resolver.supports(null)
    }

    // ------------------------------------------------------------------
    // 5. Несуществующий файл
    // ------------------------------------------------------------------
    def "резолвер возвращает null для несуществующего файла"() {
        given:
        def tmp = File.createTempDir()
        def resolver = new LocalFileDataSourceIncludeResolver(tmp)

        expect:
        resolver.supports('missing.xml')
        resolver.resolve('missing.xml') == null
    }

    // ------------------------------------------------------------------
    // 6. Ошибка: include есть, но резолвер не зарегистрирован
    // ------------------------------------------------------------------
    def "DataSourceRegistry.create бросает исключение, если include не резолвится"() {
        given:
        DataSourceRegistry.register(new TestSqlProvider())
        def cfg = new CustomConfig()
        cfg.include = 'unknown.xml'

        when:
        DataSourceRegistry.create(cfg, [:])

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('unknown.xml')
    }

    // ------------------------------------------------------------------
    // 7. Интеграция: DataSourceRegistry.create резолвит include
    // ------------------------------------------------------------------
    def "DataSourceRegistry.create подменяет конфиг по include"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'db.json').text =
                '{"provider":"sql","jdbcUrl":"jdbc:h2:mem:from-include","user":"sa","password":""}'

        DataSourceIncludeResolvers.register(new LocalFileDataSourceIncludeResolver(tmp))
        DataSourceRegistry.register(new TestSqlProvider())

        def cfg = new CustomConfig()
        cfg.include = 'db.json'

        when:
        def ds = DataSourceRegistry.create(cfg, [:])

        then:
        ds != null
        ds.next()
        ds.row.ok == true
    }

    // ------------------------------------------------------------------
    // 8. Неизвестный формат внутри JSON
    // ------------------------------------------------------------------
    def "резолвер бросает исключение для неизвестного provider в JSON"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'bad.json').text = '{"provider":"kafka"}'
        def resolver = new LocalFileDataSourceIncludeResolver(tmp)

        when:
        resolver.resolve('bad.json')

        then:
        def e = thrown(IllegalArgumentException)
        e.message.contains('Unknown provider')
    }
}
