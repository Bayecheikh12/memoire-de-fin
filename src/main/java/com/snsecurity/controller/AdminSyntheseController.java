package com.snsecurity.controller;

import java.time.LocalDate;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.snsecurity.service.PerimetreService;
import com.snsecurity.service.SyntheseService;

import lombok.RequiredArgsConstructor;

// Synthese trimestrielle des plaintes de la commune, imprimable. Reserve a
// ROLE_ADMIN par SecurityConfig (/admin/synthese/**).
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/synthese")
public class AdminSyntheseController {

    private final SyntheseService syntheseService;
    private final PerimetreService perimetreService;

    @GetMapping
    public String synthese(@RequestParam(required = false) Integer annee,
                           @RequestParam(required = false) Integer trimestre,
                           Authentication authentication, Model model) {
        LocalDate aujourdhui = LocalDate.now();
        int a = annee != null ? annee : aujourdhui.getYear();
        int t = trimestre != null ? trimestre : (aujourdhui.getMonthValue() - 1) / 3 + 1;
        Long communeId = perimetreService.communeDe(authentication).getId();
        model.addAttribute("synthese", syntheseService.calculer(a, t, communeId));
        model.addAttribute("annees", java.util.stream.IntStream.rangeClosed(aujourdhui.getYear() - 2, aujourdhui.getYear())
                .boxed().toList());
        return "admin/synthese";
    }
}
