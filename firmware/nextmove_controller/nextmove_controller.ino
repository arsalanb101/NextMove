#include <LiquidCrystal.h>
#include <BluetoothSerial.h>
#include <string.h>

// LCD pin assignments
LiquidCrystal lcd(23, 22, 21, 19, 18, 17);

// Bluetooth interface
BluetoothSerial SerialBT;

// Confirmation button
const int BUTTON_PIN = 27;

// Debouncing variables
const unsigned long DEBOUNCE_MS = 50;

bool lastReading = HIGH;
bool stableState = HIGH;

unsigned long lastChangeTime = 0;

bool bluetoothReady = false;
bool wasConnected = false;

void showMessage(const char* line1, const char* line2) {
    lcd.clear();

    lcd.setCursor(0, 0);
    lcd.print(line1);

    lcd.setCursor(0, 1);
    lcd.print(line2);
}

void setup() {
    Serial.begin(115200);

    lcd.begin(16, 2);

    pinMode(BUTTON_PIN, INPUT_PULLUP);

    lastReading = digitalRead(BUTTON_PIN);
    stableState = lastReading;

    showMessage("NextMove Mark I", "Starting...");

    bluetoothReady = static_cast<bool>(
      SerialBT.begin("ESP32-Buttons")
    );

    if (bluetoothReady) {
        Serial.println("Bluetooth started!");
        showMessage("NEXTMOVE", "Connect phone");
    } else {
        Serial.println("Bluetooth failed!");
        showMessage("Bluetooth error", "Check ESP32");
    }
}

void checkButton() {
    bool reading = digitalRead(BUTTON_PIN);

    if (reading != lastReading) {
        lastChangeTime = millis();
        lastReading = reading;
    }

    if (millis() - lastChangeTime >= DEBOUNCE_MS) {
        if (reading != stableState) {
            stableState = reading;

            if (stableState == LOW) {
                Serial.println("Button pressed!");

                if (bluetoothReady && SerialBT.hasClient()) {
                    SerialBT.write((uint8_t)'1');
                } else {
                    showMessage("No connection", "Connect phone");
                }
            }
        }
    }
}

void checkBluetooth() {
    if (!bluetoothReady) {
        return;
    }

    static char message[34];
    static size_t length = 0;
    static bool receiving = false;
    static bool overflow = false;

    bool connected = SerialBT.hasClient();

    if (connected != wasConnected) {
        wasConnected = connected;

        length = 0;
        receiving = false;
        overflow = false;

        if (connected) {
            showMessage("NEXTMOVE", "Phone connected");
        } else {
            showMessage("Disconnected", "Connect phone");
        }
    }

    if (!connected) {
        return;
    }

    while (SerialBT.available()) {
        char c = SerialBT.read();

        // Beginning of a new LCD message
        if (c == '@') {
            length = 0;
            receiving = true;
            overflow = false;
            continue;
        }

        if (receiving) {

            // End of the message
            if (c == '\n') {
                message[length] = '\0';

                if (!overflow) {
                    char* separator = strchr(message, '|');

                    if (separator != nullptr) {
                        *separator = '\0';

                        char* line1 = message;
                        char* line2 = separator + 1;

                        if (strlen(line1) <= 16 &&
                            strlen(line2) <= 16) {

                            showMessage(line1, line2);
                        }
                    }
                }

                receiving = false;
                length = 0;
                overflow = false;

            } else if (c != '\r') {
                if (length < sizeof(message) - 1) {
                    message[length++] = c;
                } else {
                    overflow = true;
                }
            }

            continue;
        }

        // Preserve compatibility with our old app
        switch (c) {
            case '1':
                showMessage("YOUR TURN", "Make your move");
                break;

            case '2':
                showMessage("OPPONENT MOVED", "Check phone");
                break;

            case '3':
                showMessage("WAITING...", "Opponent's turn");
                break;
        }
    }
}

void loop() {
    checkBluetooth();
    checkButton();
}