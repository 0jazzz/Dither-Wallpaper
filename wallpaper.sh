#!/usr/bin/env bash
# Production-ready control script for Wayland Reactive Wallpaper

# Detect the directory of this script
DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" >/dev/null 2>&1 && pwd )"
BINARY="$DIR/dither-wallpaper"

start() {
    # Check if dither-wallpaper is already running (matches truncated 15-character name 'dither-wallpape')
    if pgrep -x "dither-wallpape" > /dev/null; then
        echo "Wallpaper engine is already running (PID: $(pgrep -x 'dither-wallpape'))."
    else
        # Verify the binary exists before launching
        if [ ! -f "$BINARY" ]; then
            echo "Error: Binary '$BINARY' not found. Please compile the engine first."
            echo "Run: g++ -O3 engine.cpp -o dither-wallpaper \`pkg-config --cflags --libs gtk+-3.0 gtk-layer-shell-0 epoxy\` -lm"
            exit 1
        fi
        
        # Launch binary disowned in the background
        "$BINARY" > /dev/null 2>&1 &
        echo "Interactive wallpaper active."
    fi
}

stop() {
    if pgrep -x "dither-wallpape" > /dev/null; then
        killall -9 dither-wallpaper 2>/dev/null
        echo "Wallpaper engine stopped."
    else
        echo "Wallpaper engine is not running."
    fi
}

restart() {
    stop
    sleep 0.5
    start
}

case "$1" in
    start)
        start
        ;;
    stop)
        stop
        ;;
    restart)
        restart
        ;;
    *)
        echo "Usage: $0 {start|stop|restart}"
        exit 1
        ;;
esac
