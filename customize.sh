[ "$API" = 36 ] || abort "Requires Android 16"
[ "$ARCH" = arm64 ] || abort "Requires ARM64"
grep -q 'BL8800Pro_EEA' /vendor/build.prop || abort "Wrong vendor"
grep -q 'ThermalCameraService_exec' /vendor/etc/selinux/vendor_file_contexts || abort "Missing stock SELinux policy"
set_perm_recursive "$MODPATH/system" 0 0 0755 0644
set_perm "$MODPATH/system/bin/ThermalCameraService" 0 2000 0755 u:object_r:ThermalCameraService_exec:s0

set_perm "$MODPATH/system/lib64/libflrprint.so" 0 0 0644 u:object_r:system_lib_file:s0
