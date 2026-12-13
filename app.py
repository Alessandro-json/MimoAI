
import logging
import time

from contextlib import asynccontextmanager
from typing import Annotated

from fastapi import (
    FastAPI,
    File,
    Form,
    HTTPException,
    Request,
    UploadFile
)

from PIL import Image, UnidentifiedImageError

from model_loader import load_videomae
from inference import predict_frames


# ==========================================
# CONFIGURATION
# ==========================================

logger = logging.getLogger("mimoai.cloud")

NUM_FRAMES = 16

MAX_FRAME_BYTES = 2 * 1024 * 1024
MAX_TOTAL_BYTES = 16 * 1024 * 1024


# ==========================================
# SERVER STARTUP
# ==========================================

@asynccontextmanager
async def lifespan(app: FastAPI):

    logger.info("Loading fine-tuned VideoMAE...")

    model, id2label = load_videomae()

    app.state.model = model
    app.state.id2label = id2label

    logger.info("VideoMAE ready")

    yield


# ==========================================
# FASTAPI APPLICATION
# ==========================================

app = FastAPI(
    title="MimoAI VideoMAE Cloud API",
    version="0.1.0",
    lifespan=lifespan
)


# ==========================================
# GET /health
# ==========================================

@app.get("/health")
def health(request: Request):

    model = request.app.state.model

    device = next(model.parameters()).device

    return {
        "status": "ok",
        "model": "videomae_base_16_mimetics",
        "num_frames": NUM_FRAMES,
        "device": str(device)
    }


# ==========================================
# POST /predict
# ==========================================

@app.post("/predict")
def predict(
    request: Request,

    frames: Annotated[
        list[UploadFile],
        File(description="16 ordered JPEG frames")
    ],

    target: Annotated[str | None, Form()] = None
):

    start = time.perf_counter()

    # ======================================
    # 1. VALIDATE FRAME COUNT
    # ======================================

    if len(frames) != NUM_FRAMES:
        raise HTTPException(
            status_code=422,
            detail=(
                f"Expected {NUM_FRAMES} JPEG frames, "
                f"received {len(frames)}"
            )
        )

    jpeg_frames = []
    total_bytes = 0

    # ======================================
    # 2. READ JPEG FRAMES
    # ======================================

    for i, frame in enumerate(frames):

        if frame.content_type != "image/jpeg":
            raise HTTPException(
                status_code=415,
                detail=f"Frame {i}: expected image/jpeg"
            )

        data = frame.file.read(
            MAX_FRAME_BYTES + 1
        )

        if not data:
            raise HTTPException(
                status_code=422,
                detail=f"Frame {i} is empty"
            )

        if len(data) > MAX_FRAME_BYTES:
            raise HTTPException(
                status_code=413,
                detail=f"Frame {i} exceeds 2 MiB"
            )

        total_bytes += len(data)

        if total_bytes > MAX_TOTAL_BYTES:
            raise HTTPException(
                status_code=413,
                detail="JPEG payload exceeds 16 MiB"
            )

        jpeg_frames.append(data)

    # ======================================
    # 3. VIDEOMAE INFERENCE
    # ======================================

    try:

        result = predict_frames(
            request.app.state.model,
            request.app.state.id2label,
            jpeg_frames
        )

    except (
        ValueError,
        UnidentifiedImageError,
        OSError,
        Image.DecompressionBombError
    ) as exc:

        raise HTTPException(
            status_code=422,
            detail=f"Invalid JPEG input: {exc}"
        ) from exc

    except Exception as exc:

        logger.exception("VideoMAE inference failed")

        raise HTTPException(
            status_code=500,
            detail="Inference failed"
        ) from exc

    # ======================================
    # 4. CREATE JSON RESPONSE
    # ======================================

    response = {
        "model": "videomae_base_16_mimetics",
        **result,
        "payload_bytes": total_bytes,
        "handler_ms": round(
            (time.perf_counter() - start) * 1000,
            2
        )
    }

    if target is not None:
        response["target"] = target

    return response
