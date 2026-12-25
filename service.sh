#!/system/bin/sh
set -e
cd "${0%/*}"
umask 077
exec > start.log 2>&1
for n in $(seq 1 90); do
 [ "$(getprop sys.boot_completed)" = 1 ] && break
 sleep 2
done
[ "$(getprop sys.boot_completed)" = 1 ]
[ "$(getprop ro.build.version.sdk)" = 36 ]
[ "$(getprop ro.product.model)" = BL8800Pro ]
[ "$(getenforce)" = Enforcing ]
uid=$(stat -c %u /data/user_de/0/nl.simon.warmte)
[ "$uid" -ge 10000 ]
ctx=/system_ext/etc/selinux/system_ext_service_contexts
cp "$ctx" labels
printf '\nThermalCameraService u:object_r:bv_flir_native:s0\nbv.lepton.live u:object_r:bv_flir_bridge:s0\n' >>labels
chmod 644 labels
chcon u:object_r:service_contexts_file:s0 labels
mount --bind "$PWD/labels" "$ctx"
magiskpolicy --live 'type bv_flir_native service_manager_type' 'type bv_flir_bridge service_manager_type' 'allow ThermalCameraService bv_flir_native service_manager { add find }' 'allow magisk bv_flir_native service_manager find' 'allow magisk bv_flir_bridge service_manager { add find }' 'allow untrusted_app_29 bv_flir_bridge service_manager find'
LD_PRELOAD=/system/lib64/libflrprint.so /debug_ramdisk/su -p -g 1000 -Z u:r:ThermalCameraService:s0 -s /system/bin/ThermalCameraService 1000 </dev/null >/dev/null 2>&1 &
sleep 3
CLASSPATH=/system/etc/lepton/bridge.jar /debug_ramdisk/su -p -g 1000 1000 -c "exec app_process /system/bin --nice-name=BVLepton Bridge $uid" </dev/null &
