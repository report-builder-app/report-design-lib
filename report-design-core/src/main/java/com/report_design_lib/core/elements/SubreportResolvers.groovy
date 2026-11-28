package com.report_design_lib.core.elements

import com.report_design_lib.core.Report

class SubreportResolvers {
    private static final List<SubreportResolver> explicit = []

    static void register(SubreportResolver r) { explicit << r }
    static void clear() { explicit.clear() }

    /**
     * Резолвит подотчёт по выражению через зарегистрированные
     * SubreportResolver (ServiceLoader).
     *
     * @throws IllegalStateException если ни один провайдер не смог разрешить
     */
    static Report resolve(String expression) {
        if (!expression) throw new IllegalStateException("Subreport expression is null or empty")
        def all = explicit + ServiceLoader.load(SubreportResolver).toList()
        for (SubreportResolver p : all) {
            if (p.supports(expression)) {
                def r = p.resolve(expression)
                if (r != null) return r
            }
        }
        throw new IllegalStateException("Cannot resolve subreport: '$expression'")
    }
}
