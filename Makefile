.PHONY: check android check-android check-workspace avd dual single run

ANDROID_HOME ?= $(HOME)/Library/Android/sdk
ifeq ($(shell uname -s),Darwin)
JAVA_HOME ?= /Applications/Android Studio.app/Contents/jbr/Contents/Home
export JAVA_HOME
endif
export ANDROID_HOME

check: check-workspace check-android

check-workspace:
	pnpm install --frozen-lockfile
	pnpm run check
	test -s AGENTS.md && grep -Fxq '@AGENTS.md' CLAUDE.md
	bash -n tooling/avd.sh
	bash -n tooling/run-emulator.sh
	bash -n tooling/fixture.sh
	bash -n tooling/runner-fixture.sh
	bash -n tooling/gamenative-fixture.sh
	bash -n tooling/art-fixture.sh

android:
	cd apps/launcher && ./gradlew :app:assembleDebug

check-android: home-probe check-launcher-version
	python3 -B tooling/test_home_probe.py
	cd apps/launcher && ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRehearsal

avd:
	./tooling/avd.sh create

dual:
	./tooling/avd.sh dual

single:
	./tooling/avd.sh single

run: android
	./tooling/run-emulator.sh

.PHONY: fixture
fixture: android
	./tooling/fixture.sh

.PHONY: runner-fixture
runner-fixture: android
	./tooling/runner-fixture.sh

.PHONY: gamenative-fixture
gamenative-fixture:
	./tooling/gamenative-fixture.sh

.PHONY: art-fixture
art-fixture:
	bash tooling/art-fixture.sh

.PHONY: theme-probe
theme-probe:
	cd apps/launcher && ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

.PHONY: home-probe
home-probe:
	cd apps/launcher && ./gradlew :app:assembleHomeProbe

.PHONY: launcher-version launcher-major launcher-minor check-launcher-version launcher-release

launcher-version:
	python3 tooling/launcher_version.py show

launcher-major launcher-minor:
	python3 tooling/launcher_version.py $(@:launcher-%=%)

check-launcher-version: launcher-version
	python3 -B -m unittest discover -s tooling -p 'test_launcher_version.py'
	python3 -B -m unittest discover -s tooling -p 'test_rehearsal.py'

launcher-release: check-launcher-version
	python3 tooling/launcher_version.py check
	cd apps/launcher && ./gradlew :app:assembleRelease
	python3 tooling/launcher_version.py check --apk apps/launcher/app/build/outputs/apk/release/app-release-unsigned.apk

.PHONY: rehearsal
rehearsal:
	python3 -B tooling/rehearsal.py
