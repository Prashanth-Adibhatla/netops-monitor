# Secrets Directory (NOT committed to version control)

Create the following files before running `docker compose up`:

- `db_password.txt` — plain text PostgreSQL password
- `firebase_service_account.json` — Firebase Admin SDK service account key (downloaded from Firebase Console)
- `jwt_signing_key.txt` — symmetric or PEM private key used by the local auth-server to sign JWTs

Add this entire `secrets/` directory (except this README) to `.gitignore`.

Example:
```bash
echo "changeme_dev_password" > db_password.txt
echo "a-long-random-signing-secret" > jwt_signing_key.txt
# firebase_service_account.json downloaded manually from Firebase Console
```
