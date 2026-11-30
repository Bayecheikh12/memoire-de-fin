// Bouton "Copier" de la page de confirmation (code de suivi).
document.addEventListener('DOMContentLoaded', function () {
    var bouton = document.getElementById('boutonCopier');
    var reference = document.getElementById('reference');
    if (!bouton || !reference) {
        return;
    }
    bouton.addEventListener('click', function () {
        if (navigator.clipboard) {
            navigator.clipboard.writeText(reference.textContent.trim()).then(function () {
                bouton.innerHTML = '<i class="bi bi-check2"></i> Copié';
            });
        }
    });
});
