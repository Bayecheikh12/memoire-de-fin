// Remplace les attributs onclick/onsubmit, bloques par la Content-Security-Policy :
// - data-confirmation="message" sur un <form> : demande confirmation avant l'envoi ;
// - data-action="imprimer" sur un bouton : ouvre la boite d'impression.
document.addEventListener('DOMContentLoaded', function () {
    document.querySelectorAll('form[data-confirmation]').forEach(function (formulaire) {
        formulaire.addEventListener('submit', function (evenement) {
            if (!window.confirm(formulaire.getAttribute('data-confirmation'))) {
                evenement.preventDefault();
            }
        });
    });
    document.querySelectorAll('[data-action="imprimer"]').forEach(function (bouton) {
        bouton.addEventListener('click', function () {
            window.print();
        });
    });
});
