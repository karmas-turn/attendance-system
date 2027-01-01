FROM python:3.10-slim
WORKDIR /app

# InsightFace builds a small Cython extension, so it needs a C/C++ toolchain.
# OpenCV needs libgl/glib at runtime.
RUN apt-get update && apt-get install -y --no-install-recommends \
        build-essential libgl1 libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
# insightface's setup.py imports Cython/numpy, so install them first and build without isolation.
RUN pip install --no-cache-dir "setuptools<70" wheel cython numpy==1.26.4 \
    && grep -v '^insightface' requirements.txt > /tmp/req-base.txt \
    && pip install --no-cache-dir -r /tmp/req-base.txt \
    && pip install --no-cache-dir --no-build-isolation insightface==0.7.3

COPY app ./app
EXPOSE 8001
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8001"]
