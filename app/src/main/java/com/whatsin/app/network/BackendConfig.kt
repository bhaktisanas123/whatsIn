package com.whatsin.app.network

object BackendConfig {
    /**
     * The deployed API that every user's app talks to (so nobody types an IP address).
     *
     * TODO: after deploying the FastAPI backend (e.g. on Render), replace this with your
     * real https URL, with no trailing slash. Example: "https://whatsin-api.onrender.com"
     *
     * Debug builds can still override it from the "Developer: change server URL" box on the
     * login screen, and that choice is remembered.
     */
    const val DEFAULT_URL = "https://whatsin-hofu.onrender.com"
}
