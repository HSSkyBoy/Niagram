import os
import asyncio
import contextlib
import html
import logging
from pathlib import Path
from sys import argv

from pyrogram import Client
from pyrogram.errors import FloodWait
from pyrogram.types import InputMediaDocument, LinkPreviewOptions

logging.basicConfig(
    level=logging.INFO,
    format="[%(asctime)s] %(levelname)s [%(name)s]: %(message)s",
    datefmt="%H:%M:%S",
)
logging.getLogger("pyrogram.syncer").setLevel(logging.WARNING)

raw_api_id = (os.environ.get("APP_ID") or os.environ.get("TELEGRAM_APP_ID") or "").strip()
api_hash = (os.environ.get("APP_HASH") or os.environ.get("TELEGRAM_APP_HASH") or "").strip()
bot_session_string = (os.environ.get("HELPER_BOT_SESSION_STRING") or "").strip() or None
artifacts_path = Path("artifacts")
test_version = argv[3] == "test" if len(argv) > 3 else None
metadata_chat_id = argv[4].strip() if len(argv) > 4 and argv[4].strip() else None

def find_apk(abi: str) -> Path | None:
    return next((apk for apk in artifacts_path.rglob("*.apk") if abi in apk.name), None)

def get_commit_info():
    commit_id_raw = os.environ.get("COMMIT_ID") or "unknown"
    commit_id = commit_id_raw[:7]
    commit_url = os.environ.get("COMMIT_URL") or "https://github.com/HSSkyBoy/Niagram/commits"
    commit_message = os.environ.get("COMMIT_MESSAGE") or "unknown"
    return commit_id, commit_url, commit_message

def get_caption() -> str:
    commit_id, commit_url, commit_message = get_commit_info()
    tag = "#updateBeta" if test_version else "#updateRelease"
    pre = "Test version." if test_version else "Release version."
    caption = f"{tag}\n{pre}\n\n"
    caption += f"Commit Message:\n<blockquote expandable>{html.escape(commit_message)}</blockquote>\n\n"
    caption += f"See commit details [{commit_id}]({commit_url})"
    return caption

def get_document() -> list["InputMediaDocument"]:
    documents = []
    abis = ["universal", "arm64-v8a", "x86_64"]
    for abi in abis:
        if apk := find_apk(abi):
            documents.append(
                InputMediaDocument(
                    media = str(apk),
                )
            )
    if not documents:
        raise FileNotFoundError("No APK artifacts found")
    base_caption = get_caption()
    if base_caption and len(base_caption) > 1024:
        base_caption = base_caption[:1020] + "..."
    documents[-1].caption = base_caption
    return documents

def get_metadata():
    commit_id = "<code>" + (os.environ.get("COMMIT_ID") or "unknown")[:7] + "</code>"
    commit_message = "<code>" + html.escape(os.environ.get("COMMIT_MESSAGE") or "unknown") + "</code>"
    build_timestamp = "<code>" + (os.environ.get("BUILD_TIMESTAMP") or "-1") + "</code>"
    tag = "#updateBeta" if test_version else "#updateRelease"
    return f"{tag}\n{build_timestamp} {commit_id}\n{commit_message}"

async def send_to_channel(client: "Client", cid: str):
    with contextlib.suppress(ValueError):
        cid = int(cid)
    documents = get_document()
    print("Uploading to Telegram:", flush=True)
    for document in documents:
        p = Path(document.media)
        size_mb = p.stat().st_size / (1024 * 1024) if p.exists() else 0
        print(f"- {document.media} ({size_mb:.2f} MB)", flush=True)
    await asyncio.wait_for(
        client.send_media_group(
            cid,
            media = documents,
        ),
        timeout = 300,
    )
    print("Successfully uploaded media group to channel!", flush=True)

async def send_metadata(client: "Client", cid: str):
    with contextlib.suppress(ValueError):
        cid = int(cid)
    await asyncio.wait_for(
        client.send_message(
            chat_id = cid,
            text = get_metadata(),
        ),
        timeout = 60,
    )
    print("Successfully sent metadata!", flush=True)

def get_client(api_id: int, bot_token: str):
    kwargs = {
        "api_id": api_id,
        "api_hash": api_hash,
        "in_memory": True,
        "ipv6": False,
        "max_concurrent_transmissions": 2,
    }
    if bot_session_string:
        kwargs["session_string"] = bot_session_string
    else:
        kwargs["bot_token"] = bot_token
    return Client("helper_bot", **kwargs)

async def main():
    if not raw_api_id or not api_hash:
        raise RuntimeError("APP_ID and APP_HASH secrets must be configured.")
    api_id = int(raw_api_id)

    bot_token = argv[1]
    chat_id = argv[2]
    max_attempts = 3
    max_flood_wait_s = 180

    for attempt in range(1, max_attempts + 1):
        logging.info(f"Starting upload session (attempt {attempt}/{max_attempts})...")
        client = get_client(api_id, bot_token)
        try:
            await client.start()
            await send_to_channel(client, chat_id)
            if metadata_chat_id and str(metadata_chat_id).strip() != str(chat_id).strip():
                await send_metadata(client, metadata_chat_id)
            logging.info("Upload finished successfully.")
            return
        except FloodWait as e:
            wait_s = int(getattr(e, "value", 0) or 0)
            logging.error(f"Attempt {attempt} hit Telegram FloodWait ({wait_s}s): {e}")
            if attempt == max_attempts or wait_s <= 0 or wait_s > max_flood_wait_s:
                raise
            logging.info(f"Waiting {wait_s + 2}s before retrying...")
            await asyncio.sleep(wait_s + 2)
        except Exception as e:
            logging.error(f"Attempt {attempt} failed: {e}", exc_info=True)
            if attempt == max_attempts:
                raise
            await asyncio.sleep(5)
        finally:
            with contextlib.suppress(Exception):
                if client.is_connected:
                    await client.stop()

if __name__ == "__main__":
    asyncio.run(main())
