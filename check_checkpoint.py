
from pathlib import Path
import torch

# ==========================================
# CHECKPOINT PATH
# ==========================================

BASE_DIR = Path(__file__).resolve().parent
CHECKPOINT_PATH = BASE_DIR / "weights" /"videoMAE"/ "best.pt"

print("Checkpoint path:", CHECKPOINT_PATH)

assert CHECKPOINT_PATH.is_file(), (
    f"Checkpoint non trovato: {CHECKPOINT_PATH}"
)

print("Checkpoint trovato!")
print(
    "Dimensione:",
    round(CHECKPOINT_PATH.stat().st_size / 1024**2, 2),
    "MB"
)

# ==========================================
# LOAD CHECKPOINT
# ==========================================

checkpoint = torch.load(
    CHECKPOINT_PATH,
    map_location="cpu",
    weights_only=True
)

print("\n=== CHECKPOINT CONTENT ===")
print("Keys:", list(checkpoint.keys()))

# ==========================================
# MODEL METADATA
# ==========================================

for key in [
    "model_name",
    "epoch",
    "num_classes",
    "num_frames",
    "best_top1",
    "best_loss"
]:
    if key in checkpoint:
        print(f"{key}: {checkpoint[key]}")

# ==========================================
# VERIFY MODEL WEIGHTS
# ==========================================

if "model_state_dict" in checkpoint:
    state_dict = checkpoint["model_state_dict"]
elif "state_dict" in checkpoint:
    state_dict = checkpoint["state_dict"]
else:
    raise RuntimeError(
        "Non trovo lo state_dict del modello!"
    )

assert isinstance(state_dict, dict)

print("\nTensori del modello:", len(state_dict))

head = state_dict.get("classifier.weight")

assert head is not None, (
    "Classification head non trovata!"
)

print("Classifier weight shape:", tuple(head.shape))

assert head.shape[0] == 400, (
    "Il modello non ha 400 classi!"
)

if "num_frames" in checkpoint:
    assert checkpoint["num_frames"] == 16

print("\n✓ Checkpoint leggibile!")
print("✓ State dict presente!")
print("✓ Classification head K400 verificata!")
