FROM python:3.12-slim

WORKDIR /workspace/backend

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    libsndfile1 \
    git \
    && rm -rf /var/lib/apt/lists/*

COPY backend/requirements.txt /workspace/backend/requirements.txt
RUN pip install --no-cache-dir -r /workspace/backend/requirements.txt

COPY ml /workspace/ml
COPY backend /workspace/backend

ENV PYTHONPATH=/workspace:/workspace/backend
ENV DJANGO_SETTINGS_MODULE=voiceclone_backend.settings
EXPOSE 8000

CMD ["sh", "-c", "python manage.py migrate --noinput && gunicorn voiceclone_backend.wsgi:application --bind 0.0.0.0:8000 --workers 2 --timeout 120"]
