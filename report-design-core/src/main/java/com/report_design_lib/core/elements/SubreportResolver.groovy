package com.report_design_lib.core.elements

import com.report_design_lib.core.Report

interface SubreportResolver {
    /** Может ли провайдер разрешить данное имя. */
    boolean supports(String expression)

    /** Возвращает Report или null, если не удалось разрешить. */
    Report resolve(String expression)
}