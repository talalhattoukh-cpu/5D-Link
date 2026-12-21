package com.fivedlink.app;

import android.app.AlertDialog;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridView;
import android.widget.TextView;
import java.io.IOException;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h780dp-port-mdpi",shadows=ControlLifecycleTest.CameraShadow.class)
public class ControlLifecycleTest {
    @Implements(value=CameraSession.class,isInAndroidSdk=false)
    public static class CameraShadow {
        static List<String> deleted;
        static String protectedPath, disconnectedPath, event;
        static String[] remaining;
        static int scans, captures, closes;
        static java.util.concurrent.CountDownLatch scanStarted, finishScan;
        @Implementation protected void __constructor__(UsbDeviceConnection connection,int id,String libs,String files,Consumer<String> log) { }
        @Implementation protected void deleteCameraFileNative(long handle,String path) throws IOException {
            if(path.equals(disconnectedPath)) throw new IOException("No such device (-52)");
            if(path.equals(protectedPath)) throw new IOException("Camera file is protected (-6)");
            deleted.add(path);
        }
        @Implementation protected String[] scanNative(long handle,boolean raw) {
            scans++;
            if(scanStarted!=null) {
                scanStarted.countDown();
                try { if(!finishScan.await(5,java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Scan release timed out"); }
                catch(InterruptedException failure) { throw new AssertionError(failure); }
            }
            return remaining;
        }
        @Implementation protected long[] telemetryNative(long handle,boolean legacy) { return new long[]{0,0,0}; }
        @Implementation protected void close() { closes++; }
        @Implementation protected String waitNative(long handle,int timeout) { return event; }
        @Implementation protected String captureToCardNative(long handle) { captures++;return "/DCIM/IMG_9999.JPG"; }
    }
    @Before public void reset() {
        AppLanguage.save(org.robolectric.RuntimeEnvironment.getApplication(),"en");
        CameraShadow.deleted=new ArrayList<>();CameraShadow.remaining=new String[0];
        CameraShadow.protectedPath=null;CameraShadow.disconnectedPath=null;CameraShadow.event=null;CameraShadow.scans=0;CameraShadow.captures=0;CameraShadow.closes=0;CameraShadow.scanStarted=null;CameraShadow.finishScan=null;
    }
    @Test public void idleEventWaitDoesNotPulseButRealOperationsDoAndSettle() throws Exception {
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        ConnectionPulse indicator=new ConnectionPulse(a);
        indicator.state(ConnectionPulse.State.CONNECTED);
        CameraSession camera=new CameraSession(null,0,"","",line->{});
        camera.setActivityListener(indicator::activity);
        camera.waitForPhotoEvent(100);assertFalse(indicator.isPulsing());
        CameraShadow.event="/DCIM/IMG_0001.JPG";
        camera.waitForPhotoEvent(100);assertTrue(indicator.isPulsing());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));assertFalse(indicator.isPulsing());
        indicator.state(ConnectionPulse.State.CONNECTING);indicator.activity(true);assertTrue(indicator.isPulsing());
        indicator.state(ConnectionPulse.State.DISCONNECTED);assertFalse(indicator.isPulsing());
        indicator.activity(true);assertFalse(indicator.isPulsing());
        a.finish();
    }
    @Test public void deletionRequiresConfirmationAndUsesOnlySelectedPaths() throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();CameraGalleryView gallery=gallery(a);
            String jpg="/DCIM/100EOS5D/IMG_0001.JPG",raw="/DCIM/100EOS5D/IMG_0001.CR2",other="/DCIM/101EOS5D/IMG_0001.JPG";
            gallery.showPaths(new String[]{jpg,raw,other});
            invoke(a,"confirmBatchDelete",new Class[]{List.class},List.of(jpg,raw,"/DCIM/unknown.JPG",jpg));
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            String message=((TextView)dialog.findViewById(android.R.id.message)).getText().toString();
            assertTrue(message.contains("Selected files: 2"));assertTrue(message.contains("camera CF card"));assertTrue(message.contains("Phone copies will be kept"));
            AtomicReference<?> pending=get(a,"batchDelete");assertNull(pending.get());
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();shadowOf(Looper.getMainLooper()).idle();assertNull(pending.get());
            invoke(a,"confirmBatchDelete",new Class[]{List.class},List.of(jpg,raw));
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
            Object batch=pending.get();assertEquals(List.of(jpg,raw),get(batch,"paths"));
            // Native deletion fails protected files without deleting the paired or same-named file.
            CameraShadow.protectedPath=raw;CameraShadow.remaining=new String[]{raw,other};
            CameraSession camera=new CameraSession(null,0,"","",line->{});
            int ticket=get(a,"generation");
            process(a,ticket,camera,batch);shadowOf(Looper.getMainLooper()).idle();
            process(a,ticket,camera,batch);shadowOf(Looper.getMainLooper()).idle();
            assertEquals(List.of(jpg),CameraShadow.deleted);assertTrue(gallery.contains(raw));assertTrue(gallery.contains(other));assertFalse(gallery.contains(jpg));
            assertNull(pending.get());assertEquals(1,(int)get(batch,"failed"));assertEquals(1,CameraShadow.scans);
            process(a,ticket,camera,batch);assertEquals(1,CameraShadow.scans);assertEquals(0,CameraShadow.captures);
        }
    }
    @Test public void disconnectionStopsDeletionBeforeUnprocessedFiles() throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();CameraGalleryView gallery=gallery(a);
            String first="/DCIM/A.JPG",second="/DCIM/B.CR2";gallery.showPaths(new String[]{first,second});
            invoke(a,"confirmBatchDelete",new Class[]{List.class},List.of(first,second));
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
            AtomicReference<?> pending=get(a,"batchDelete");Object batch=pending.get();
            CameraShadow.disconnectedPath=first;
            process(a,get(a,"generation"),new CameraSession(null,0,"","",line->{}),batch);
            shadowOf(Looper.getMainLooper()).idle();
            assertNull(pending.get());assertTrue(CameraShadow.deleted.isEmpty());assertEquals(0,CameraShadow.scans);assertNull(get(a,"selectedDevice"));
        }
    }
    @Test public void languageRestartWaitsForWorkerAndSaveThenAppliesRtlWithoutShutterReplay() throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();gallery(a);((java.util.concurrent.atomic.AtomicInteger)get(a,"cameraWorkers")).set(1);
            invoke(a,"showUtilityPage",new Class[]{String.class},"Settings");
            invoke(a,"showLanguageSettings",new Class[]{});
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();dialog.getListView().performItemClick(dialog.getListView().getAdapter().getView(2,null,dialog.getListView()),2,2);
            assertFalse((boolean)get(a,"languageRecreating"));assertNotNull(get(a,"selectedDevice"));assertTrue((boolean)invoke(a,"shouldCloseForLanguage",new Class[]{}));
            Class<?> photo=Class.forName("com.fivedlink.app.MainActivity$PreviewPhoto");Constructor<?> constructor=photo.getDeclaredConstructor(java.io.File.class,String.class);constructor.setAccessible(true);
            set(a,"savingPhoto",constructor.newInstance(new java.io.File(a.getCacheDir(),"pending.jpg"),"pending.jpg"));((java.util.concurrent.atomic.AtomicInteger)get(a,"cameraWorkers")).set(0);
            invoke(a,"maybeRestartForLanguage",new Class[]{});assertFalse((boolean)get(a,"languageRecreating"));
            set(a,"savingPhoto",null);invoke(a,"maybeRestartForLanguage",new Class[]{});shadowOf(Looper.getMainLooper()).idle();
            MainActivity restarted=c.get();assertEquals("ar",restarted.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertEquals(View.LAYOUT_DIRECTION_RTL,((View)get(restarted,"root")).getLayoutDirection());assertEquals("Settings",get(restarted,"selectedTab"));assertEquals(0,CameraShadow.captures);
        }
    }
    @Test public void realWorkerClosesBeforeRecreationAndReconnectsThroughPermissionFlow() throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();gallery(a);UsbDevice device=get(a,"selectedDevice");
            set(device,"mName","/dev/bus/usb/001/002");set(device,"mVendorId",0x04a9);set(device,"mProductId",0x3101);
            set(device,"mConfigurations",new android.hardware.usb.UsbConfiguration[0]);
            org.robolectric.shadows.ShadowUsbManager manager=shadowOf(a.getSystemService(android.hardware.usb.UsbManager.class));
            manager.addOrUpdateUsbDevice(device,true);
            CameraShadow.scanStarted=new java.util.concurrent.CountDownLatch(1);CameraShadow.finishScan=new java.util.concurrent.CountDownLatch(1);
            invoke(a,"startSession",new Class[]{UsbDevice.class},device);
            assertTrue(CameraShadow.scanStarted.await(5,java.util.concurrent.TimeUnit.SECONDS));
            invoke(a,"showLanguageSettings",new Class[]{});AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            dialog.getListView().performItemClick(dialog.getListView().getAdapter().getView(1,null,dialog.getListView()),1,1);
            assertFalse((boolean)get(a,"languageRecreating"));assertEquals(0,CameraShadow.closes);
            manager.addOrUpdateUsbDevice(device,false);CameraShadow.finishScan.countDown();
            ((java.util.concurrent.ExecutorService)get(a,"worker")).submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(1,CameraShadow.closes);assertFalse((boolean)get(a,"languageRecreating"));
            shadowOf(Looper.getMainLooper()).idle();MainActivity restarted=c.get();
            assertEquals("ru",restarted.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertSame(device,get(restarted,"selectedDevice"));assertNotNull(get(restarted,"permissionRequest"));assertEquals(0,CameraShadow.captures);
        } finally { if(CameraShadow.finishScan!=null)CameraShadow.finishScan.countDown(); }
    }
    @Test public void stoppingDeletionKeepsAllUnprocessedFilesAndRawTilesDoNotFetchWholeFiles() throws Exception {
        try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=c.get();CameraGalleryView gallery=gallery(a);String first="/DCIM/A.JPG",second="/DCIM/B.CR2";
            gallery.showPaths(new String[]{first,second});invoke(a,"showGallery",new Class[]{});
            invoke(a,"queueVisibleThumbnails",new Class[]{List.class},List.of(second));
            AtomicReference<?> thumbs=get(a,"thumbnailRequests");assertEquals(Collections.emptyList(),thumbs.get());
            invoke(a,"confirmBatchDelete",new Class[]{List.class},List.of(first,second));
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();
            AtomicReference<?> pending=get(a,"batchDelete");Object batch=pending.get();
            CameraSession camera=new CameraSession(null,0,"","",line->{});process(a,get(a,"generation"),camera,batch);shadowOf(Looper.getMainLooper()).idle();
            invoke(a,"stopBatchCopy",new Class[]{});CameraShadow.remaining=new String[]{second};process(a,get(a,"generation"),camera,batch);shadowOf(Looper.getMainLooper()).idle();
            assertEquals(List.of(first),CameraShadow.deleted);assertTrue(gallery.contains(second));assertNull(pending.get());assertEquals(1,(int)get(batch,"processed"));
        }
    }
    @Test public void selectionActionsFitAndTranslateInAllLanguages() throws Exception {
        for(String code:AppLanguage.CODES) {
            AppLanguage.save(org.robolectric.RuntimeEnvironment.getApplication(),code);
            try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()) {
                MainActivity a=c.get();CameraGalleryView gallery=gallery(a);gallery.showPaths(new String[]{"/DCIM/A.JPG","/DCIM/A.CR2"});
                ((Button)get(gallery,"selectButton")).performClick();
                GridView grid=get(gallery,"grid");for(int i=0;i<2;i++)grid.performItemClick(grid.getAdapter().getView(i,null,grid),i,i);
                LinearLayoutMeasure(gallery);
                ViewGroup row=get(gallery,"selectionActions");
                for(String name:new String[]{"selectButton","copyButton","deleteButton"}) {
                    Button b=get(gallery,name);assertEquals(View.VISIBLE,b.getVisibility());assertTrue(b.getWidth()>=48);assertTrue(b.getRight()<=row.getWidth());
                    if(!code.equals("en"))assertFalse(b.getText().toString().startsWith("Delete"));
                }
                Button delete=get(gallery,"deleteButton");assertTrue(delete.isEnabled());
            }
        }
    }
    private static void LinearLayoutMeasure(View view){ view.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY));view.layout(0,0,360,780); }
    private static CameraGalleryView gallery(MainActivity a)throws Exception {
        Constructor<UsbDevice> constructor=UsbDevice.class.getDeclaredConstructor();constructor.setAccessible(true);set(a,"selectedDevice",constructor.newInstance());
        CameraGalleryView gallery=get(a,"cameraGallery");gallery.setConnected();return gallery;
    }
    private static void process(MainActivity a,int ticket,CameraSession camera,Object batch)throws Exception {invoke(a,"deleteNextPhoto",new Class[]{int.class,CameraSession.class,batch.getClass()},ticket,camera,batch);}
    private static <T>T get(Object target,String key)throws Exception {Field f=target.getClass().getDeclaredField(key);f.setAccessible(true);return (T)f.get(target);}
    private static void set(Object target,String key,Object value)throws Exception {Field f=target.getClass().getDeclaredField(key);f.setAccessible(true);f.set(target,value);}
    private static Object invoke(Object target,String name,Class<?>[] types,Object... args)throws Exception {Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(target,args);}
}
