package com.snsecurity.controller;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

// Page affichee par Spring Security quand un utilisateur connecte tente
// d'ouvrir une page reservee a un autre role (ex : un agent sur /admin/utilisateurs).
@Controller
public class PageErreurController {

    @RequestMapping("/acces-refuse")
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String accesRefuse(Model model) {
        model.addAttribute("statusCode", HttpStatus.FORBIDDEN.value());
        model.addAttribute("message", "Vous n'avez pas les droits nécessaires pour accéder à cette page.");
        return "erreur";
    }
}
