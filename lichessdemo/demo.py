import os
import json
import time
import threading
import queue
import requests
import serial
import chess

from dotenv import load_dotenv

load_dotenv()

TOKEN = os.getenv("TOKEN")

if not TOKEN:
    raise RuntimeError("Missing Lichess token in .env")

HEADERS = {"Authorization": f"Bearer {TOKEN}"}

BASE = "https://lichess.org/api"
PORT = "COM4"

# Physical buttons -> destination squares
BUTTONS = {
    b"3": "c4",
    b"1": "d4",
    b"2": "e4",
}

# Opponent destination squares -> LED commands
LEDS = {
    "c5": b"3",
    "d5": b"2",
    "e5": b"1",
}

events = queue.Queue()


def listen(game_id):
    """Receive live game events from Lichess."""

    url = f"{BASE}/board/game/stream/{game_id}"

    try:
        with requests.get(
            url,
            headers=HEADERS,
            stream=True,
            timeout=(10, 90)
        ) as response:

            response.raise_for_status()

            for line in response.iter_lines():
                if line:
                    events.put(json.loads(line))

        events.put({"type": "error", "message": "Game stream closed"})

    except Exception as error:
        events.put({"type": "error", "message": str(error)})


def main():

    account = requests.get(
        f"{BASE}/account",
        headers=HEADERS,
        timeout=10
    )
    account.raise_for_status()
    my_id = account.json()["id"]

    game_id = input("Enter Lichess game ID: ").strip()

    board = None
    previous_moves = []
    pending_ply = None
    last_press = {}
    status = None

    with serial.Serial(PORT, 115200, timeout=0.05) as esp:

        print("ESP32 connected!")

        threading.Thread(
            target=listen,
            args=(game_id,),
            daemon=True
        ).start()

        print("Waiting for Lichess...")

        while True:

            # Process incoming game updates
            while not events.empty():

                event = events.get()
                event_type = event["type"]

                if event_type == "error":
                    print(event["message"])
                    return

                if event_type == "gameFull":

                    if event["white"].get("id") != my_id:
                        print("For this demo, please play as White.")
                        return

                    if event["variant"]["key"] != "standard":
                        print("Please use standard chess.")
                        return

                    state = event["state"]

                elif event_type == "gameState":
                    state = event

                else:
                    continue

                moves = state["moves"].split()
                status = state["status"]

                # Identify new opponent moves
                if event_type == "gameState":

                    for index in range(len(previous_moves), len(moves)):

                        move = moves[index]

                        # Black's move
                        if index % 2 == 1:

                            square = move[2:4]

                            print(f"Opponent played: {move}")

                            if square in LEDS:
                                esp.write(LEDS[square])
                                print(f"LED activated: {square}")
                            else:
                                print("Outside our demo squares.")

                # Reconstruct current chess position
                board = chess.Board()

                for move in moves:
                    board.push_uci(move)

                previous_moves = moves

                if pending_ply is not None and len(moves) > pending_ply:
                    pending_ply = None

                if status not in ("started", "created"):
                    print(f"Game ended: {status}")
                    return

                if board.turn == chess.WHITE:
                    print("Your turn. Press a button.")

            # Receive physical button presses
            button = esp.read(1)

            if button not in BUTTONS:
                continue

            # Debouncing
            now = time.monotonic()
            elapsed = now - last_press.get(button, 0)
            last_press[button] = now

            if elapsed < 0.1:
                continue

            if board is None or status != "started":
                continue

            if board.turn != chess.WHITE or pending_ply is not None:
                print("Wait for your turn.")
                continue

            destination = chess.parse_square(BUTTONS[button])

            # Find legal moves to the selected square
            legal_moves = [
                move for move in board.legal_moves
                if move.to_square == destination
            ]

            if len(legal_moves) != 1:
                print("No unique legal move to this square.")
                continue

            move = legal_moves[0].uci()

            print(f"Button {button.decode()} -> {move}")

            pending_ply = len(previous_moves)

            response = requests.post(
                f"{BASE}/board/game/{game_id}/move/{move}",
                headers=HEADERS,
                timeout=10
            )

            if response.ok:
                print(f"Move submitted: {move}")
            else:
                print(f"Move rejected: {response.text}")
                pending_ply = None


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print("\nDisconnected.")