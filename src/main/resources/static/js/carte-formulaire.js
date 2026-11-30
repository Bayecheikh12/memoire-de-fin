// Carte du formulaire citoyen : un clic (ou "Ma position") place un
// marqueur deplacable, dont les coordonnees remplissent les champs caches
// latitude / longitude. Facultatif : sans JavaScript, le formulaire reste
// utilisable avec la seule adresse texte.
document.addEventListener('DOMContentLoaded', function () {
    var conteneur = document.getElementById('carteSelection');
    var champLat = document.getElementById('latitude');
    var champLng = document.getElementById('longitude');
    var texte = document.getElementById('textePosition');
    var boutonPosition = document.getElementById('boutonMaPosition');
    var boutonEffacer = document.getElementById('boutonEffacerPosition');
    if (!conteneur || typeof L === 'undefined') {
        return;
    }

    var CENTRE = [14.7480, -17.3800]; // centre de Thiaroye-sur-Mer
    var carte = L.map(conteneur).setView(CENTRE, 14);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; contributeurs OpenStreetMap'
    }).addTo(carte);

    var marqueur = null;

    function placer(lat, lng, centrer) {
        lat = Math.round(lat * 1e6) / 1e6;
        lng = Math.round(lng * 1e6) / 1e6;
        if (marqueur) {
            marqueur.setLatLng([lat, lng]);
        } else {
            marqueur = L.marker([lat, lng], { draggable: true }).addTo(carte);
            marqueur.on('dragend', function () {
                var p = marqueur.getLatLng();
                placer(p.lat, p.lng, false);
            });
        }
        if (centrer) {
            carte.setView([lat, lng], 17);
        }
        champLat.value = lat;
        champLng.value = lng;
        texte.textContent = 'Position sélectionnée : ' + lat.toFixed(5) + ', ' + lng.toFixed(5)
            + ' (vous pouvez déplacer le marqueur).';
        boutonEffacer.classList.remove('d-none');
    }

    function effacer() {
        if (marqueur) {
            carte.removeLayer(marqueur);
            marqueur = null;
        }
        champLat.value = '';
        champLng.value = '';
        texte.textContent = 'Aucune position sélectionnée.';
        boutonEffacer.classList.add('d-none');
    }

    carte.on('click', function (e) {
        placer(e.latlng.lat, e.latlng.lng, false);
    });

    boutonEffacer.addEventListener('click', effacer);

    boutonPosition.addEventListener('click', function () {
        if (!navigator.geolocation) {
            texte.textContent = 'La géolocalisation n\'est pas disponible sur cet appareil.';
            return;
        }
        texte.textContent = 'Recherche de votre position…';
        navigator.geolocation.getCurrentPosition(
            function (pos) {
                placer(pos.coords.latitude, pos.coords.longitude, true);
            },
            function () {
                texte.textContent = 'Position introuvable : autorisez la localisation ou cliquez sur la carte.';
            },
            { enableHighAccuracy: true, timeout: 10000 }
        );
    });

    // Apres une erreur de validation, le serveur renvoie les valeurs saisies :
    // on remet le marqueur la ou il etait.
    if (champLat.value && champLng.value) {
        placer(parseFloat(champLat.value), parseFloat(champLng.value), true);
    }
});
