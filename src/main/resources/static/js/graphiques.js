// Graphiques du tableau de bord (Chart.js). Les donnees sont deja agregees
// cote serveur (StatistiqueService) et posees dans un bloc JSON
// <script type="application/json" id="donneesGraphiques"> : ce bloc n'est pas
// execute, il reste donc compatible avec la Content-Security-Policy (aucun
// script inline autorise).
document.addEventListener('DOMContentLoaded', function () {
    var bloc = document.getElementById('donneesGraphiques');
    var donnees = null;
    try {
        donnees = bloc ? JSON.parse(bloc.textContent) : null;
    } catch (e) {
        donnees = null;
    }
    if (!donnees || typeof Chart === 'undefined') {
        return;
    }

    var VERT = '#0b4ea2';
    var ENCRE = '#4a5568';
    var GRILLE = '#e6ebf2';

    Chart.defaults.font.family = '"Inter", system-ui, sans-serif';
    Chart.defaults.font.size = 12;
    Chart.defaults.color = ENCRE;
    Chart.defaults.plugins.legend.display = false;
    Chart.defaults.plugins.tooltip.backgroundColor = '#0f1e33';
    Chart.defaults.plugins.tooltip.padding = 10;
    Chart.defaults.plugins.tooltip.cornerRadius = 8;
    Chart.defaults.maintainAspectRatio = false;

    function axeValeurs() {
        return {
            beginAtZero: true,
            ticks: { precision: 0 },
            grid: { color: GRILLE },
            border: { display: false }
        };
    }

    function axeLibelles() {
        return { grid: { display: false }, border: { color: GRILLE } };
    }

    function pluriel(n) {
        return n + (n > 1 ? ' signalements' : ' signalement');
    }

    // Une seule serie : la couleur de marque, pas de legende (le titre la nomme).
    var mois = document.getElementById('graphMois');
    if (mois) {
        new Chart(mois, {
            type: 'line',
            data: {
                labels: donnees.mois.labels,
                datasets: [{
                    data: donnees.mois.valeurs,
                    borderColor: VERT,
                    backgroundColor: 'rgba(11, 78, 162, 0.10)',
                    borderWidth: 2,
                    fill: true,
                    tension: 0.3,
                    pointRadius: 4,
                    pointHoverRadius: 6,
                    pointBackgroundColor: '#fff',
                    pointBorderColor: VERT,
                    pointBorderWidth: 2
                }]
            },
            options: {
                interaction: { mode: 'index', intersect: false },
                scales: { x: axeLibelles(), y: axeValeurs() },
                plugins: { tooltip: { callbacks: { label: function (c) { return pluriel(c.parsed.y); } } } }
            }
        });
    }

    // Barres horizontales : chaque statut porte sa couleur ET son libelle
    // sur l'axe, l'identification ne repose donc jamais sur la couleur seule.
    var statuts = document.getElementById('graphStatuts');
    if (statuts) {
        new Chart(statuts, {
            type: 'bar',
            data: {
                labels: donnees.statuts.labels,
                datasets: [{
                    data: donnees.statuts.valeurs,
                    backgroundColor: donnees.statuts.couleurs,
                    borderRadius: 4,
                    borderSkipped: 'start',
                    barThickness: 22
                }]
            },
            options: {
                indexAxis: 'y',
                scales: { x: axeValeurs(), y: axeLibelles() },
                plugins: { tooltip: { callbacks: { label: function (c) { return pluriel(c.parsed.x); } } } }
            }
        });
    }

    var categories = document.getElementById('graphCategories');
    if (categories) {
        new Chart(categories, {
            type: 'bar',
            data: {
                labels: donnees.categories.labels,
                datasets: [{
                    data: donnees.categories.valeurs,
                    backgroundColor: VERT,
                    borderRadius: 4,
                    borderSkipped: 'start',
                    maxBarThickness: 22
                }]
            },
            options: {
                indexAxis: 'y',
                scales: { x: axeValeurs(), y: axeLibelles() },
                plugins: { tooltip: { callbacks: { label: function (c) { return pluriel(c.parsed.x); } } } }
            }
        });
    }
});
