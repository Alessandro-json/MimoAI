
package com.example.mimoai.network

object EndpointConfig {

    // URL pubblico stampato da Colab/ngrok.
    // NON aggiungere /health alla fine.
    const val CLOUD_BASE_URL =
        "https://flap-underpay-factual.ngrok-free.dev"

    // Endpoint già presente nel notebook.
    const val HEALTH_PATH = "/health"
}
