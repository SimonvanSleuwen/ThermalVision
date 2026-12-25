package com.android.server.lepton;
import java.io.*;
public class NvRAMAgentHelper {
 public static byte[] readFlirCalibationData(){
  try(DataInputStream d=new DataInputStream(new FileInputStream("/mnt/vendor/nvdata/APCFG/APRDEB/FLIR_CALIB"))){
   if(d.readUnsignedByte()!=1)throw new IOException();
   int n=d.readUnsignedShort();
   if(n<22||n>20479)throw new IOException();
   byte[] buf=new byte[n];d.readFully(buf);
   if(buf[0]!=80||buf[1]!=75||buf[2]!=3||buf[3]!=4)throw new IOException();
   System.out.println("Factory calibration read: "+n);return buf;
  }catch(IOException ex){throw new IllegalStateException("FLIR calibration unavailable",ex);}
 }
 public static void writeFlirCalibationData(byte[] data){throw new SecurityException();}
}
