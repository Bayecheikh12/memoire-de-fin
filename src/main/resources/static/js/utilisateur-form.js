// Confort visuel : masque les categories quand le role ADMIN est choisi
// (le service les ignore de toute facon pour un admin).
document.addEventListener('DOMContentLoaded', function () {
    var bloc = document.getElementById('blocCategories');
    var radios = document.querySelectorAll('input[name="role"]');
    if (!bloc) {
        return;
    }
    function appliquer() {
        var admin = document.querySelector('input[name="role"]:checked');
        bloc.classList.toggle('d-none', admin !== null && admin.value === 'ADMIN');
    }
    radios.forEach(function (r) { r.addEventListener('change', appliquer); });
    appliquer();
});
