-- T-107a: cuenta de invitado. Hash BCrypt del secreto con el que una cuenta de
-- invitado vuelve a entrar cuando su token caduca. Solo lo tienen las cuentas
-- con proveedor_auth = 'INVITADO'; el resto lo deja a NULL. Al registrarse el
-- invitado de verdad (T-107b) se borra. Idempotente.
ALTER TABLE usuario ADD COLUMN IF NOT EXISTS secreto_invitado VARCHAR(100);
