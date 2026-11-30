// Carte du back-office : charge les signalements (JSON) selon les filtres
// et les affiche en points colores par statut.
document.addEventListener('DOMContentLoaded', function () {
    var conteneur = document.getElementById('carteAdmin');
    var formulaire = document.getElementById('filtresCarte');
    var compteur = document.getElementById('compteurCarte');
    if (!conteneur || !formulaire || typeof L === 'undefined') {
        return;
    }

    var CENTRE = [14.7480, -17.3800]; // centre de Thiaroye-sur-Mer
    var carte = L.map(conteneur).setView(CENTRE, 14);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; contributeurs OpenStreetMap'
    }).addTo(carte);

    var calque = L.featureGroup().addTo(carte);

    // Les textes viennent des citoyens : on construit le popup avec des
    // noeuds DOM (textContent), jamais en concatenant du HTML.
    function creerPopup(m) {
        var bloc = document.createElement('div');

        var reference = document.createElement('div');
        reference.className = 'reference';
        reference.textContent = m.reference;

        var titre = document.createElement('div');
        titre.className = 'fw-semibold my-1';
        titre.textContent = m.titre;

        var details = document.createElement('div');
        details.className = 'small text-ink-2 mb-2';
        details.textContent = m.categorie + ' · ' + m.statutLibelle;

        var lien = document.createElement('a');
        lien.href = formulaire.dataset.url.replace(/carte\/donnees$/, 'signalements/' + m.id);
        lien.className = 'small';
        lien.textContent = 'Ouvrir le signalement →';

        bloc.append(reference, titre, details, lien);
        return bloc;
    }

    function charger() {
        var parametres = new URLSearchParams(new FormData(formulaire));
        fetch(formulaire.dataset.url + '?' + parametres.toString(), { headers: { 'Accept': 'application/json' } })
            .then(function (reponse) {
                if (!reponse.ok) {
                    throw new Error('HTTP ' + reponse.status);
                }
                return reponse.json();
            })
            .then(function (marqueurs) {
                calque.clearLayers();
                marqueurs.forEach(function (m) {
                    L.circleMarker([m.latitude, m.longitude], {
                        radius: 9,
                        color: '#ffffff',
                        weight: 2,
                        fillColor: m.couleur,
                        fillOpacity: 0.95
                    }).bindPopup(creerPopup(m)).bindTooltip(m.titre).addTo(calque);
                });
                compteur.textContent = marqueurs.length;
                if (marqueurs.length > 0) {
                    carte.fitBounds(calque.getBounds(), { padding: [40, 40], maxZoom: 15 });
                }
            })
            .catch(function () {
                compteur.textContent = '?';
            });
    }

    formulaire.addEventListener('change', charger);
    formulaire.addEventListener('submit', function (e) {
        e.preventDefault();
        charger();
    });
    charger();
});
