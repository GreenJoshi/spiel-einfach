FROM python:3.14-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir --require-hashes -r requirements.txt \
    && useradd --uid 10001 --no-create-home spiele \
    && install -d -o spiele -g spiele -m 700 /data
COPY server.py bgg.py gameupc.py updates.py guest.py ./
COPY guest ./guest
USER spiele
VOLUME /data
CMD ["python", "server.py", "serve"]
