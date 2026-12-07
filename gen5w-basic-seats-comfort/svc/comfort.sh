#!/system/bin/sh
# Gen5W Basic Seat Comfort, HMG-API version: its service (Comfort.java under app_process, as the
# system user). HMGAPI_MOD is set, so the car goes through HMG-API's vehicle service
# (hmgapid vehicle / vehicle-do, as listed in mod.json) and the settings are HMG-API's.
if [ -f /data/nemesis/apps/deflight.comfort/bin/comfort.jar ]; then
    echo "the NEMESIS-only Basic Seat Comfort is installed: this copy does nothing (remove one of them)"
    while :; do sleep 3600; done
fi
export CLASSPATH=$HMGAPI_MOD_DIR/comfort.jar
exec app_process /system/bin com.deflight.comfort.root.Comfort
