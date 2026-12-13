FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PORT=7860

RUN useradd -m -u 1000 user

WORKDIR /app

COPY requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir --upgrade pip && \
    pip install --no-cache-dir -r /app/requirements.txt

COPY --chown=user:user . /app
RUN sed -i 's/\r$//' /app/start.sh && \
    mkdir -p /app/uploads && \
    chown -R user:user /app/uploads && \
    chmod +x /app/start.sh

USER user

EXPOSE 7860

CMD ["./start.sh"]
