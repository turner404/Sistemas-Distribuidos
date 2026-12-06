all: clean compile

compile:
	javac *.java

clean:
ifeq ($(OS),Windows_NT)
	del *.class
else
	rm -f *.class
endif