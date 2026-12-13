
import io
import time

import numpy as np
import torch
import torch.nn.functional as F


from PIL import Image
from transformers import VideoMAEImageProcessor

from model_loader import BASE_MODEL


# ==========================================
# CONFIGURATION
# ==========================================

NUM_FRAMES = 16
IMAGE_SIZE = 224

processor = VideoMAEImageProcessor.from_pretrained(
    BASE_MODEL
)

MEAN = torch.tensor(
    processor.image_mean,
    dtype=torch.float32
).view(1, 3, 1, 1)

STD = torch.tensor(
    processor.image_std,
    dtype=torch.float32
).view(1, 3, 1, 1)


# ==========================================
# 1. PREPROCESSING
# ==========================================


def preprocess_jpeg_frames(jpeg_frames):

    if len(jpeg_frames) != NUM_FRAMES:
        raise ValueError(
            f"Expected {NUM_FRAMES} frames, "
            f"got {len(jpeg_frames)}"
        )

    frames = []

    for i, jpeg_bytes in enumerate(jpeg_frames):

        # ==================================
        # 1. DECODE JPEG
        # ==================================

        with Image.open(io.BytesIO(jpeg_bytes)) as img:

            if img.format != "JPEG":
                raise ValueError(
                    f"Frame {i} is not a JPEG"
                )

            width, height = img.size

            if (
                width < 32 or height < 32
                or width * height > 12_000_000
            ):
                raise ValueError(
                    f"Invalid frame dimensions: "
                    f"{width}x{height}"
                )

            rgb = np.array(
                img.convert("RGB")
            )

        # ==================================
        # 2. CONVERT TO TENSOR
        # ==================================

        # [H,W,3] -> [1,3,H,W]
        x = (
            torch.from_numpy(rgb)
            .permute(2, 0, 1)
            .unsqueeze(0)
            .float() / 255.0
        )

        # ==================================
        # 3. VIDEOMAE RESIZE
        # ==================================

        x = F.interpolate(
            x,
            size=(IMAGE_SIZE, IMAGE_SIZE),
            mode="bilinear",
            align_corners=False
        )

        frames.append(x.squeeze(0))

    # ======================================
    # 4. STACK AND NORMALIZE
    # ======================================

    # [16,3,224,224]
    pixel_values = torch.stack(
        frames,
        dim=0
    )

    pixel_values = (
        pixel_values - MEAN
    ) / STD

    # [1,16,3,224,224]
    return pixel_values.unsqueeze(0).contiguous()


# ==========================================
# 2. INFERENCE
# ==========================================

@torch.inference_mode()
def predict_frames(model, id2label, jpeg_frames):

    device = next(model.parameters()).device

    start = time.perf_counter()

    # JPEG -> VideoMAE tensor
    pixel_values = preprocess_jpeg_frames(
        jpeg_frames
    )

    preprocess_ms = (
        time.perf_counter() - start
    ) * 1000

    pixel_values = pixel_values.to(device)

    if device.type == "cuda":
        torch.cuda.synchronize()

    inference_start = time.perf_counter()

    # One single forward pass
    logits = model(
        pixel_values=pixel_values
    ).logits

    if device.type == "cuda":
        torch.cuda.synchronize()

    inference_ms = (
        time.perf_counter() - inference_start
    ) * 1000

    # ======================================
    # RESULTS
    # ======================================

    probabilities = torch.softmax(
        logits.float(),
        dim=-1
    )

    scores, indices = probabilities.topk(
        5,
        dim=-1
    )

    top5 = []

    for index, score in zip(
        indices[0].tolist(),
        scores[0].tolist()
    ):

        if id2label is not None:
            label = id2label.get(
                index,
                id2label.get(str(index), f"CLASS_{index}")
            )
        else:
            label = f"CLASS_{index}"

        top5.append({
            "class_index": index,
            "label": label,
            "score": round(float(score), 5)
        })

    return {
        "prediction": top5[0],
        "top5": top5,
        "num_frames": NUM_FRAMES,
        "preprocess_ms": round(preprocess_ms, 2),
        "inference_ms": round(inference_ms, 2)
    }
