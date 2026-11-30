// Confort visuel uniquement : masque les champs de coordonnees quand
// "rester anonyme" est coche. La vraie garantie (un signalement anonyme
// n'enregistre jamais ces donnees) est appliquee cote serveur, dans
// SignalementService, donc ce script reste sans danger meme s'il
// est bloque ou modifie par l'utilisateur.
document.addEventListener('DOMContentLoaded', function () {
    var anonymeCheckbox = document.getElementById('anonyme');
    var blocDeclarant = document.getElementById('blocDeclarant');
    if (!anonymeCheckbox || !blocDeclarant) {
        return;
    }

    function appliquerVisibilite() {
        var estAnonyme = anonymeCheckbox.checked;
        blocDeclarant.classList.toggle('d-none', estAnonyme);
        blocDeclarant.querySelectorAll('input').forEach(function (champ) {
            champ.disabled = estAnonyme;
        });
    }

    anonymeCheckbox.addEventListener('change', appliquerVisibilite);
    appliquerVisibilite();
});

// Categorie "Autre" : affiche le champ "Precisez le type de probleme" et le
// rend obligatoire. Le serveur verifie la meme regle (SignalementController).
document.addEventListener('DOMContentLoaded', function () {
    var categorie = document.getElementById('categorieId');
    var blocPrecision = document.getElementById('blocPrecision');
    var precision = document.getElementById('precisionCategorie');
    if (!categorie || !blocPrecision || !precision) {
        return;
    }

    function estAutre() {
        var option = categorie.options[categorie.selectedIndex];
        return option !== undefined && option.getAttribute('data-autre') === 'true';
    }

    function appliquerVisibilite() {
        var autre = estAutre();
        blocPrecision.classList.toggle('d-none', !autre);
        precision.required = autre;
        precision.disabled = !autre;
    }

    categorie.addEventListener('change', function () {
        appliquerVisibilite();
        if (estAutre()) {
            precision.focus();
        }
    });
    appliquerVisibilite();
});
