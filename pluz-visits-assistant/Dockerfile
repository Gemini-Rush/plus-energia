# Asistente de WhatsApp de Pluz (FastAPI). Railway pone PORT; en local, 8000.
FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    APP_TZ=America/Lima

WORKDIR /app

COPY requirements.txt .
RUN pip install -r requirements.txt

COPY app/ ./app/

# Usuario sin privilegios. data/ es donde va SESIONES_DB por defecto (data/sesiones.db).
RUN useradd --create-home --uid 10001 asistente \
    && mkdir -p /app/data \
    && chown -R asistente:asistente /app/data
USER asistente

EXPOSE 8000

# Forma de shell para que se expanda ${PORT}; exec deja a uvicorn como PID 1 y recibe el SIGTERM de Railway.
CMD exec uvicorn app.main:app --host 0.0.0.0 --port ${PORT:-8000}
