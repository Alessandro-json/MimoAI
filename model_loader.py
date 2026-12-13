
from pathlib import Path

import torch
from transformers import (
    VideoMAEConfig,
    VideoMAEForVideoClassification
)

# ==========================================
# 1. CONFIGURATION
# ==========================================

"""
best.pt===best before resume
epoch: 10
num_classes: 400
num_frames: 16
best_top1: 0.5529411764705883
best_loss: 1.9940680337056298

"""
BASE_MODEL = "MCG-NJU/videomae-base-finetuned-kinetics"

BASE_DIR = Path(__file__).resolve().parent
CHECKPOINT_PATH = BASE_DIR / "weights" /"videoMAE"/ "best.pt"


DEVICE = torch.device(
    "cuda" if torch.cuda.is_available() else "cpu"
)

# ==========================================
# 2. LOAD CHECKPOINT
# ==========================================

def load_videomae():

    assert CHECKPOINT_PATH.is_file(), (
        f"Checkpoint non trovato: {CHECKPOINT_PATH}"
    )

    checkpoint = torch.load(
        CHECKPOINT_PATH,
        map_location="cpu",
        weights_only=True
    )

    assert checkpoint["model_name"] == "VideoMAE_Base_16"
    assert checkpoint["num_classes"] == 400
    assert checkpoint["num_frames"] == 16

    print("✓ Checkpoint caricato")
    print("Epoch:", checkpoint["epoch"])
    print("Best Top-1:", checkpoint["best_top1"] * 100)

    # ======================================
    # 3. RECONSTRUCT MODEL ARCHITECTURE
    # ======================================

    config = VideoMAEConfig.from_pretrained(
        BASE_MODEL
    )

    config.num_labels = 400

    # Preserve the original output labels
    id2label = {
        int(k): str(v)
        for k, v in checkpoint["id2label"].items()
    }

    assert len(id2label) == 400

    config.id2label = id2label
    config.label2id = {
        label: idx
        for idx, label in id2label.items()
    }

    model = VideoMAEForVideoClassification(
        config
    )

    print("✓ Architettura VideoMAE ricostruita")

    # ======================================
    # 4. LOAD FINE-TUNED WEIGHTS
    # ======================================

    model.load_state_dict(
        checkpoint["model_state_dict"],
        strict=True
    )

    print("✓ Pesi Mimetics caricati")

    # ======================================
    # 5. INFERENCE MODE
    # ======================================

    model = model.to(DEVICE)
    model.eval()

    assert model.classifier.out_features == 400

    print("\n========== VIDEOMAE READY ==========")
    print("Device:", DEVICE)
    print("Classes:", model.config.num_labels)
    print("Frames:", model.config.num_frames)
    print("Parameters:", sum(
        p.numel() for p in model.parameters()
    ))

    return model, id2label


# ==========================================
# 6. TEST LOADING
# ==========================================

if __name__ == "__main__":

    model, id2label = load_videomae()

    print("\n✓ Model loaded successfully!")
