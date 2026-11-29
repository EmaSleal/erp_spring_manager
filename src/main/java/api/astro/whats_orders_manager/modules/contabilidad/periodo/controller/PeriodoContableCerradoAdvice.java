package api.astro.whats_orders_manager.modules.contabilidad.periodo.controller;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.json.MappingJackson2JsonView;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Traduce {@link PeriodoContableCerradoException} (ADR-079 §3a) a HTTP 409 Conflict con el mensaje
 * «El periodo MM-AAAA está cerrado» tanto para llamadas API/fetch como para navegación HTML.
 */
@Slf4j
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PeriodoContableCerradoAdvice {

    @ExceptionHandler(PeriodoContableCerradoException.class)
    public ModelAndView periodoCerrado(PeriodoContableCerradoException e, HttpServletRequest request) {
        log.warn("409 periodo cerrado en {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        boolean navegador = accept != null && accept.contains("text/html")
            && !request.getRequestURI().contains("/api");

        ModelAndView mav;
        if (navegador) {
            mav = new ModelAndView("shared/error/error");
            mav.addObject("status", HttpStatus.CONFLICT.value());
            mav.addObject("error", "Período contable cerrado");
            mav.addObject("message", e.getMessage());
            mav.addObject("path", request.getRequestURI());
        } else {
            MappingJackson2JsonView json = new MappingJackson2JsonView();
            json.setModelKeys(Set.of("success", "message", "error"));
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("success", false);
            cuerpo.put("message", e.getMessage());
            cuerpo.put("error", e.getMessage());
            mav = new ModelAndView(json, cuerpo);
        }
        mav.setStatus(HttpStatus.CONFLICT);
        return mav;
    }
}
