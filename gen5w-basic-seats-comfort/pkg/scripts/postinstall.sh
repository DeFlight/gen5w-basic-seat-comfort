#!/system/bin/sh
# Basic Seat Comfort works only after the head unit restarts. Inside an install job NEMESIS holds
# this reboot until the queue is done, then shows its countdown: Restart Now, or Later.
echo "Basic Seat Comfort: restart the head unit to finish"
reboot
