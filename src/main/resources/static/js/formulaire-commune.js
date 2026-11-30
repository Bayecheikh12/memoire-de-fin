// Confort visuel : n'affiche que les categories de la commune choisie.
// Le serveur verifie de toute facon que la categorie appartient bien a la
// commune (SignalementController et SignalementService).
document.addEventListener('DOMContentLoaded', function () {
    var commune = document.getElementById('communeId');
    var categorie = document.getElementById('categorieId');
    if (!commune || !categorie) {
        return;
    }
    var groupes = categorie.querySelectorAll('optgroup[data-commune]');

    // Une seule commune : elle est choisie d'office.
    if (commune.options.length === 2 && !commune.value) {
        commune.selectedIndex = 1;
    }

    function appliquer() {
        var choisie = commune.value;
        groupes.forEach(function (groupe) {
            var visible = choisie !== '' && groupe.getAttribute('data-commune') === choisie;
            groupe.hidden = !visible;
            groupe.disabled = !visible;
        });
        var option = categorie.options[categorie.selectedIndex];
        if (option && option.parentElement && option.parentElement.disabled) {
            categorie.value = '';
            categorie.dispatchEvent(new Event('change'));
        }
    }

    commune.addEventListener('change', appliquer);
    appliquer();
});
