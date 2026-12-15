(function () {
    var pref = "system";
    try {
        pref = localStorage.getItem("sati-theme") || "system";
    } catch (e) {
        pref = "system";
    }
    var resolved = pref;
    if (pref !== "light" && pref !== "dark") {
        resolved = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
            ? "dark"
            : "light";
    }
    document.documentElement.setAttribute("data-theme", resolved);
    document.documentElement.setAttribute("data-theme-pref", pref);
})();
