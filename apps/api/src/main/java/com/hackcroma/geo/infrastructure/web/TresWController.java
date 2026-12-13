package com.hackcroma.geo.infrastructure.web;

import com.hackcroma.geo.GeoModule;
import com.hackcroma.geo.application.TresWService;
import com.hackcroma.geo.domain.TresW;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * El 3W/4W del geovisor: quién hace qué, dónde y cuándo (docs/tres-w.md).
 *
 *   GET /geo/3w?desde=2026-08-10&hasta=2026-12-31&rubro=Agua
 */
@RestController
@RequestMapping("/geo")
@GeoModule
public class TresWController {

    private final TresWService tresW;

    public TresWController(TresWService tresW) {
        this.tresW = tresW;
    }

    @GetMapping("/3w")
    public TresW tresW(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                       @RequestParam(required = false) String rubro) {
        return tresW.armar(desde, hasta, rubro);
    }
}
