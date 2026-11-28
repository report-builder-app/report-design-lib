package com.report_design_lib

import com.report_design_lib.core.ReportDsl
import com.report_design_lib.core.data_source.CollectionReportDataSource
import com.report_design_lib.core.data_source.CustomConfig
import com.report_design_lib.core.data_source.DataSourceRegistry
import com.report_design_lib.core.elements.SubreportElement
import com.report_design_lib.core.elements.SubreportResolvers
import com.report_design_lib.core.elements.resolver.LocalFileSubreportResolver
import com.report_design_lib.core.render.support.ReportFlattener
import com.report_design_lib.interfaces.DataSourceProvider
import com.report_design_lib.interfaces.ReportDataSource
import spock.lang.Specification

class SubreportIncludeSpec extends Specification {
    static class StaticProvider implements DataSourceProvider<CustomConfig> {
        String getName() { 'static' }

        Class<CustomConfig> getConfigType() { CustomConfig }

        ReportDataSource create(CustomConfig cfg, Map params) {
            new CollectionReportDataSource((cfg.options['rows'] ?: []) as List<Map<String, Object>>)
        }
    }

    def setup() {
        DataSourceRegistry.clear()
        DataSourceRegistry.register(new StaticProvider())
    }

    def cleanup() {
        SubreportResolvers.clear()
        DataSourceRegistry.clear()
    }

    // ---------- Resolve через зарегистрированный провайдер ----------

    def "expression резолвится через зарегистрированный SubreportResolver"() {
        given:
        def tmp = File.createTempDir()
        def subFile = new File(tmp, 'sub.groovy')
        subFile.text = '''
        import com.report_design_lib.core.ReportDsl

        ReportDsl.report("Sub") {
            title "Sub Report"
            bands { detail { } }
        }
        '''

        SubreportResolvers.register(new LocalFileSubreportResolver(tmp))

        def el = new SubreportElement()
        el.expression = 'sub.groovy'

        when:
        def report = el.resolveReport()

        then:
        report != null
        report.name == 'Sub'
        report.title == 'Sub Report'
    }

    // ---------- Resolve через .json ----------

    def "expression резолвится из JSON-файла"() {
        given:
        def tmp = File.createTempDir()
        def subFile = new File(tmp, 'sub.json')
        subFile.text = '''{"name":"SubJson","title":"From JSON","bands":[{"type":"DETAIL"}]}'''

        SubreportResolvers.register(new LocalFileSubreportResolver(tmp))

        def el = new SubreportElement()
        el.expression = 'sub.json'

        when:
        def report = el.resolveReport()

        then:
        report != null
        report.name == 'SubJson'
        report.title == 'From JSON'
    }

    // ---------- Ошибка: нет ни report, ни lazy, ни expression ----------

    def "resolveReport бросает IllegalStateException без report/lazy/expression"() {
        given:
        def el = new SubreportElement()

        when:
        el.resolveReport()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('Subreport has no report')
    }

    // ---------- Ошибка: expression есть, но резолвер не зарегистрирован ----------

    def "expression без зарегистрированного резолвера бросает исключение"() {
        given:
        SubreportResolvers.clear()
        def el = new SubreportElement()
        el.expression = 'missing.groovy'

        when:
        el.resolveReport()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('Cannot resolve subreport')
        e.message.contains('missing.groovy')
    }

    // ---------- Ошибка: файл не существует ----------

    def "LocalFileSubreportResolver возвращает null для несуществующего файла"() {
        given:
        def tmp = File.createTempDir()
        def resolver = new LocalFileSubreportResolver(tmp)

        expect:
        resolver.supports('missing.groovy')
        resolver.resolve('missing.groovy') == null
    }

    // ---------- supports() ----------

    def "LocalFileSubreportResolver поддерживает .groovy и .json"() {
        given:
        def resolver = new LocalFileSubreportResolver()

        expect:
        resolver.supports('sub.groovy')
        resolver.supports('sub.json')
        !resolver.supports('sub.xml')
        !resolver.supports(null)
    }

    // ---------- ReportFlattener: expression резолвится в момент flatten ----------

    def "ReportFlattener резолвит subreport по expression"() {
        given:
        def tmp = File.createTempDir()
        def subFile = new File(tmp, 'sub.groovy')
        subFile.text = '''
            import com.report_design_lib.core.ReportDsl

            ReportDsl.report("Sub") {
                bands { titleBand { label(text: "From Sub", width: 100f) } }
            }
        '''

        SubreportResolvers.register(new LocalFileSubreportResolver(tmp))

        def main = ReportDsl.report("Main") {
            bands {
                detail {
                    subreport {
                        expression 'sub.groovy'
                    }
                }
            }
            dataSource {
                custom('static') {
                    option 'rows', [[:]]
                }
            }
        }

        when:
        def rows = ReportFlattener.flatten(main, [:])

        then:
        rows[0].cells[0].subRows != null
        rows[0].cells[0].subRows[0].cells[0].value == 'From Sub'
    }

    // ---------- Несколько подотчётов: каждый резолвится своим expression ----------

    def "несколько subreport с разными expression резолвятся независимо"() {
        given:
        def tmp = File.createTempDir()
        new File(tmp, 'a.groovy').text = '''
            import com.report_design_lib.core.ReportDsl
            
            ReportDsl.report("A") {
                bands { titleBand { label(text: "A", width: 50f) } }
            }
        '''
        new File(tmp, 'b.groovy').text = '''
            import com.report_design_lib.core.ReportDsl
            
            ReportDsl.report("B") {
                bands { titleBand { label(text: "B", width: 50f) } }
            }
        '''

        SubreportResolvers.register(new LocalFileSubreportResolver(tmp))

        def main = ReportDsl.report("Main") {
            bands {
                detail {
                    subreport { expression 'a.groovy' }
                    subreport { expression 'b.groovy' }
                }
            }
            dataSource { custom('static') { option 'rows', [[:]] } }
        }

        when:
        def rows = ReportFlattener.flatten(main, [:])

        then:
        rows[0].cells[0].subRows[0].cells[0].value == 'A'
        rows[0].cells[1].subRows[0].cells[0].value == 'B'
    }

    // ---------- Цикл: A -> A по expression ----------

    def "циклический expression бросает IllegalStateException"() {
        given:
        def tmp = File.createTempDir()
        def aFile = new File(tmp, 'a.groovy')
        aFile.text = '''
            import com.report_design_lib.core.ReportDsl
            
            ReportDsl.report("A") {
                bands {
                    detail {
                        subreport { expression 'a.groovy' }
                    }
                }
                dataSource { custom('static') { option 'rows', [[:]] } }
            }
        '''

        SubreportResolvers.register(new LocalFileSubreportResolver(tmp))

        when:
        ReportFlattener.flatten(ReportDsl.report("A") {
            bands {
                detail {
                    subreport { expression 'a.groovy' }
                }
            }
            dataSource { custom('static') { option 'rows', [[:]] } }
        }, [:])

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('Cyclic subreport')
    }
}
