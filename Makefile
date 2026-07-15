# Makefile for reactive-wallpaper

CC = g++
CFLAGS = -O3 $(shell pkg-config --cflags gtk+-3.0 gtk-layer-shell-0 epoxy)
LIBS = $(shell pkg-config --libs gtk+-3.0 gtk-layer-shell-0 epoxy) -lm
TARGET = dither-wallpaper
INSTALL_DIR = /usr/local/bin

all: $(TARGET)

$(TARGET): engine.cpp
	$(CC) $(CFLAGS) engine.cpp -o $(TARGET) $(LIBS)

install: all
	# Install the core binary
	install -Dm755 $(TARGET) $(INSTALL_DIR)/dither-wallpaper
	
	# Install system-wide script commands (equivalent to your aliases)
	echo -e '#!/bin/sh\n/usr/local/bin/dither-wallpaper > /dev/null 2>&1 &' > $(INSTALL_DIR)/wall-start
	echo -e '#!/bin/sh\nkillall -9 dither-wallpaper 2>/dev/null || true' > $(INSTALL_DIR)/wall-stop
	echo -e '#!/bin/sh\n/usr/local/bin/wall-stop; sleep 0.5; /usr/local/bin/wall-start' > $(INSTALL_DIR)/wall-restart
	
	# Make commands executable
	chmod +x $(INSTALL_DIR)/wall-start $(INSTALL_DIR)/wall-stop $(INSTALL_DIR)/wall-restart
	
	@echo "Installation complete! You can now run 'wall-start', 'wall-stop', and 'wall-restart' from any terminal."

uninstall:
	rm -f $(INSTALL_DIR)/dither-wallpaper
	rm -f $(INSTALL_DIR)/wall-start
	rm -f $(INSTALL_DIR)/wall-stop
	rm -f $(INSTALL_DIR)/wall-restart
	@echo "Uninstalled successfully."

clean:
	rm -f $(TARGET)
