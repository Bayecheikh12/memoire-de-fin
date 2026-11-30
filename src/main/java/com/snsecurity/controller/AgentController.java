package com.snsecurity.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Point d'entree /agent (reserve a ROLE_AGENT par SecurityConfig). Les pages
// de travail de l'agent restent sous /admin/** (liste, detail, carte), ou le
// Perimetre limite ce qu'il voit a sa commune et a ses categories.
@Controller
public class AgentController {

    @GetMapping({"/agent", "/agent/"})
    public String espaceAgent() {
        return "redirect:/admin/dashboard";
    }
}
