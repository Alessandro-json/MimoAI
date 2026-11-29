
package com.example.mimoai.content

object ContentConfig {

    const val ANALYSIS_FPS = 5
    const val MAX_IMAGE_SIDE = 320

    const val ENABLE_SPARSE_OPTICAL_FLOW = true

    // Spostamento minimo per considerare significativo
    // un vettore optical flow, in pixel ridimensionati
    const val MIN_FLOW_DISPLACEMENT_PX = 1.5

    // Numero minimo di vettori in movimento
    // necessario per calcolare l'entropia direzionale
    const val MIN_DIRECTION_VECTORS = 5

    // Finestra temporale per la motion heatmap
    const val MOTION_WINDOW_SECONDS = 2

    // Dimensione della griglia di attività spaziale
    const val MOTION_GRID_SIZE = 3
}
