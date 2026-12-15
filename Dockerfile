
# ==========================================
# 1. PYTORCH + CUDA BASE IMAGE
# ==========================================

FROM pytorch/pytorch:2.6.0-cuda12.4-cudnn9-runtime

# ==========================================
# 2. ENVIRONMENT
# ==========================================

ENV PYTHONUNBUFFERED=1
ENV PYTHONDONTWRITEBYTECODE=1
ENV HF_HOME=/opt/hf_cache
ENV PORT=8080

WORKDIR /app

# ==========================================
# 3. INSTALL DEPENDENCIES
# ==========================================

COPY requirements.txt .

RUN python -m pip install \
    --no-cache-dir \
    -r requirements.txt

# ==========================================
# 4. CACHE VIDEOMAE CONFIGURATION
# ==========================================

RUN python -c "from transformers import VideoMAEConfig, VideoMAEImageProcessor; repo='MCG-NJU/videomae-base-finetuned-kinetics'; VideoMAEConfig.from_pretrained(repo); VideoMAEImageProcessor.from_pretrained(repo)"

# ==========================================
# 5. COPY BACKEND CODE
# ==========================================

COPY model_loader.py .
COPY inference.py .
COPY app.py .

# ==========================================
# 6. FASTAPI SERVER
# ==========================================

EXPOSE 8080

CMD ["sh", "-c", "exec python -m uvicorn app:app --host 0.0.0.0 --port ${PORT:-8080} --workers 1"]
