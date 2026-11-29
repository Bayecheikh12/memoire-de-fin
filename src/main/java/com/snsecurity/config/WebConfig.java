package com.snsecurity.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Les preuves jointes (/uploads/**) ne sont plus servies comme ressources
// statiques : PieceJointeController les envoie apres avoir verifie que le
// signalement appartient au perimetre (commune) du compte connecte.
@Configuration
public class WebConfig implements WebMvcConfigurer {
}
