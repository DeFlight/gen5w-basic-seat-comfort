#!/system/bin/sh
# Gen5W Basic Seat Comfort's root service (Comfort.java): at each start, seat heat or ventilation from
# the outside temperature. Runs as root under NEMESIS's service manager (mode=restart).
D=${0%/svc/*}
case "$D" in /*) ;; *) D=/data/nemesis/apps/deflight.comfort ;; esac
export CLASSPATH=$D/bin/comfort.jar
exec app_process /system/bin com.deflight.comfort.root.Comfort
