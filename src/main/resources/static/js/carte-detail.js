// Petite carte en lecture seule sur la page de detail d'un signalement.
document.addEventListener('DOMContentLoaded', function () {
    var conteneur = document.getElementById('carteDetail');
    if (!conteneur || typeof L === 'undefined') {
        return;
    }
    var position = [parseFloat(conteneur.dataset.lat), parseFloat(conteneur.dataset.lng)];

    var carte = L.map(conteneur, { scrollWheelZoom: false }).setView(position, 16);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; contributeurs OpenStreetMap'
    }).addTo(carte);

    L.circleMarker(position, {
        radius: 10,
        color: '#ffffff',
        weight: 2,
        fillColor: conteneur.dataset.couleur || '#0b4ea2',
        fillOpacity: 1
    }).addTo(carte);
});
