#include <LiquidCrystal.h>

// LCD connections
const int RS = 23;
const int E  = 22;
const int D4 = 21;
const int D5 = 19;
const int D6 = 18;
const int D7 = 17;

// Initialize LCD object
LiquidCrystal lcd(RS, E, D4, D5, D6, D7);

void setup() {
    Serial.begin(115200);

    // Configure a 16-column, 2-row display
    lcd.begin(16, 2);

    lcd.setCursor(0, 0);
    lcd.print("NextMove Mark 1");

    lcd.setCursor(0, 1);
    lcd.print("LCD Test!");

    Serial.println("");
}

void loop() {
    // Nothing needed for this test
}