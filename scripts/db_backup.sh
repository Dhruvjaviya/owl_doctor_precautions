#!/bin/bash
# Description: Backup the PostgreSQL database for Clinical AI SaaS

# Configurations
# To use: Set DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD environment variables
DB_HOST=${DB_HOST:-"localhost"}
DB_PORT=${DB_PORT:-"5432"}
DB_NAME=${DB_NAME:-"clinical_db"}
DB_USER=${DB_USER:-"postgres"}
export PGPASSWORD=${DB_PASSWORD:-"postgres"}

BACKUP_DIR="./backups"
TIMESTAMP=$(date +"%Y%m%d_%H%M%S")
BACKUP_FILE="${BACKUP_DIR}/${DB_NAME}_backup_${TIMESTAMP}.sql"

mkdir -p "$BACKUP_DIR"

echo "Starting backup for $DB_NAME..."
pg_dump -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" -F c -f "$BACKUP_FILE"

if [ $? -eq 0 ]; then
  echo "Backup successfully created at $BACKUP_FILE"
else
  echo "Backup failed!"
  exit 1
fi
