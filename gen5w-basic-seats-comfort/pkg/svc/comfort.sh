#!/system/bin/sh
# Gen5W Basic Seat Comfort's root service (Comfort.java): at each start, seat heat or ventilation from
# the outside temperature. Runs as root under NEMESIS's service manager (mode=restart).
D=${0%/svc/*}
case "$D" in /*) ;; *) D=/data/nemesis/apps/deflight.comfort ;; esac
# the HMG-API version is installed: it drives the seats, this copy stays idle
if [ -f /data/hmgapi/mods/gen5w-basic-seats-comfort/mod.json ]; then
    echo "the HMG-API version of Basic Seat Comfort is installed: this copy does nothing (remove one of them)"
    while :; do sleep 3600; done
fi
export CLASSPATH=$D/bin/comfort.jar
exec app_process /system/bin com.deflight.comfort.root.Comfort
