package com.report_design_lib.core.elements.resolver

import com.report_design_lib.core.Report
import com.report_design_lib.core.ReportDsl
import com.report_design_lib.core.elements.PageFormat
import com.report_design_lib.core.elements.PageOrientation
import com.report_design_lib.core.elements.SubreportResolver
import com.report_design_lib.core.elements.bands.Band
import groovy.json.JsonSlurper

class LocalFileSubreportResolver implements SubreportResolver {
    private final File baseDir

    LocalFileSubreportResolver(File baseDir = new File('.')) {
        this.baseDir = baseDir
    }

    @Override
    boolean supports(String expression) {
        expression?.endsWith('.groovy') || expression?.endsWith('.json')
    }

    @Override
    Report resolve(String expression) {
        def file = new File(baseDir, expression)
        if (!file.exists()) return null

        if (expression.endsWith('.groovy')) {
            return resolveGroovy(file)
        }
        if (expression.endsWith('.json')) {
            return resolveJson(file)
        }
        null
    }

    private Report resolveGroovy(File file) {
        def shell = new GroovyShell()
        def result = shell.evaluate(file.text)
        if (result instanceof Report) return result
        throw new IllegalStateException("Subreport '$file' did not return a Report")
    }

    private Report resolveJson(File file) {
        def json = new JsonSlurper().parse(file)

        // Простой маппинг JSON → Report через ReportDsl
        ReportDsl.report(json.name ?: file.nameWithoutExtension) {
            if (json.title) title(json.title as String)
            if (json.pageFormat) pageFormat(PageFormat.valueOf(json.pageFormat as String))
            if (json.orientation) orientation(PageOrientation.valueOf(json.orientation as String))
            if (json.queryString) queryString(json.queryString as String)

            // ----- parameters -----
            if (json.parameters instanceof List) {
                parameters {
                    json.parameters.each { p ->
                        param(
                                p.name as String,
                                resolveType(p.type as String),
                                p.defaultValue
                        )
                    }
                }
            }

            // ----- fields -----
            if (json.fields instanceof List) {
                fields {
                    json.fields.each { f ->
                        field(f.name as String, resolveType(f.type as String))
                    }
                }
            }

            // ----- styles -----
            if (json.styles instanceof List) {
                styles {
                    json.styles.each { s ->
                        style(s.name as String) {
                            if (s.fontSize || s.isBold || s.isItalic) {
                                font {
                                    if (s.fontSize) size = s.fontSize as Integer
                                    if (s.isBold)   isBold = true
                                    if (s.isItalic) isItalic = true
                                }
                            }
                            if (s.horizontalAlignment) {
                                horizontalAlignment = Alignment.valueOf(s.horizontalAlignment as String)
                            }
                            if (s.background) background = s.background
                        }
                    }
                }
            }

            // ----- bands -----
            if (json.bands instanceof List) {
                bands {
                    json.bands.each { b ->
                        def type = (b.type as String)?.toUpperCase()
                        def elements = b.elements instanceof List ? b.elements : []

                        switch (type) {
                            case 'TITLE':
                                titleBand {
                                    elements.each { el -> writeElement(delegate, el) }
                                }
                                break
                            case 'COLUMN_HEADER':
                                columnHeader {
                                    elements.each { el -> writeElement(delegate, el) }
                                }
                                break
                            case 'DETAIL':
                                detail {
                                    elements.each { el -> writeElement(delegate, el) }
                                }
                                break
                            case 'SUMMARY':
                                summary {
                                    elements.each { el -> writeElement(delegate, el) }
                                }
                                break
                        }
                    }
                }
            }
        }
    }

    // ----- helpers -----
    private static Class<?> resolveType(String type) {
        switch (type) {
            case 'String':     return String
            case 'Long':       return Long
            case 'Integer':    return Integer
            case 'Date':       return Date
            case 'BigDecimal': return BigDecimal
            default:           return String
        }
    }

    private static void writeElement(Band band, Map el) {
        switch (el.kind) {
            case 'label':
                band.label(
                        text:  el.text,
                        style: el.style,
                        width: el.width as Float,
                        height: el.height as Float
                )
                break
            case 'textField':
                band.textField(
                        expression: el.expression,
                        style:      el.style,
                        width:      el.width as Float
                )
                break
            case 'line':
                band.line(
                        y:     (el.y ?: 0) as Float,
                        width: el.width as Float
                )
                break
            case 'subreport':
                band.subreport {
                    if (el.expression) expression(el.expression as String)
                    (el.parameters ?: []).each { p ->
                        param(p.name as String, p.value)
                    }
                }
                break
        }
    }
}
