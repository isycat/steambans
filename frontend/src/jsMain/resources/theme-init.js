(function () {
    var theme = 'dark';
    try {
        if (localStorage.getItem('theme') === 'light') {
            theme = 'light';
        }
    } catch (e) {
        theme = 'dark';
    }
    var root = document.documentElement;
    if (theme === 'light') {
        root.classList.remove('dark');
        root.classList.add('light');
    } else {
        root.classList.remove('light');
        root.classList.add('dark');
    }
    function applyBody() {
        if (!document.body) return;
        if (theme === 'light') {
            document.body.classList.remove('dark');
            document.body.classList.add('light');
        } else {
            document.body.classList.remove('light');
            document.body.classList.add('dark');
        }
    }
    if (document.body) {
        applyBody();
    } else {
        document.addEventListener('DOMContentLoaded', applyBody, { once: true });
    }
})();
