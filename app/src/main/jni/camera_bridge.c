#include <android/log.h>
#include <fcntl.h>
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <unistd.h>

#include <gphoto2/gphoto2.h>
#include <gphoto2/gphoto2-port-log.h>

#define JPEG_LIMIT (32ULL * 1024 * 1024)
#define PATH_CAPACITY 1024

typedef struct {
    Camera *camera;
    GPContext *context;
    JNIEnv *env;
    jobject frontend;
    jmethodID log_method;
    int log_id;
    int initialized;
    int product_id;
    int reading_thumbnail;
    char last_error[512];
} Session;

static void ui_log(Session *session, const char *message) {
    JNIEnv *env = session->env;
    if ((*env)->ExceptionCheck(env))
        return;
    jstring text = (*env)->NewStringUTF(env, message);
    if (text) {
        (*env)->CallVoidMethod(env, session->frontend, session->log_method, text);
        (*env)->DeleteLocalRef(env, text);
    }
}

static int expected_thumbnail_error(const char *message) {
    if (strstr(message, "Could not extract JPEG thumbnail from data: No beginning/end"))
        return 1;
    const char *file_failure = strstr(message,
            "'gp_filesystem_get_file (camera->fs, folder, file, type, camera_file, context)' failed: ");
    return file_failure && (!strcmp(strrchr(file_failure, ' '), " -102")
                         || !strcmp(strrchr(file_failure, ' '), " -6"));
}

static void context_error(GPContext *context, const char *message, void *data) {
    (void) context;
    Session *session = data;
    snprintf(session->last_error, sizeof(session->last_error), "%s", message);
    if (!session->reading_thumbnail || !expected_thumbnail_error(message))
        ui_log(session, session->last_error);
}

static void driver_log(GPLogLevel level, const char *domain, const char *message, void *data) {
    Session *session = data;
    if (session->reading_thumbnail && expected_thumbnail_error(message))
        return;
    if (level == GP_LOG_ERROR || strstr(message, "Wrapped Android") ||
        strstr(message, "Claimed Android") || strstr(message, "Detected defaults:") ||
        strstr(message, "initial camera response:")) {
        char line[640];
        snprintf(line, sizeof(line), "%s: %s", domain, message);
        ui_log(session, line);
    }
}

static void fail(Session *session, const char *stage, int code) {
    JNIEnv *env = session->env;
    if ((*env)->ExceptionCheck(env))
        return;
    const char *detail = session->last_error;
    if (!*detail && session->camera) {
        const char *port_error = gp_port_get_error(session->camera->port);
        if (port_error && strcmp(port_error, "No error description available"))
            detail = port_error;
    }
    char message[860];
    snprintf(message, sizeof(message), "%s: %s (%d)%s%s", stage,
             gp_result_as_string(code), code, *detail ? " — " : "", detail);
    jclass exception = (*env)->FindClass(env, "java/io/IOException");
    if (exception)
        (*env)->ThrowNew(env, exception, message);
}

static void close_session(Session *session) {
    if (session->camera) {
        if (session->initialized)
            gp_camera_exit(session->camera, session->context);
        gp_camera_unref(session->camera);
    }
    if (session->context)
        gp_context_unref(session->context);
    if (session->log_id >= 0)
        gp_log_remove_func(session->log_id);
    if (session->frontend)
        (*session->env)->DeleteGlobalRef(session->env, session->frontend);
    free(session);
}

static Session *get_session(JNIEnv *env, jlong handle) {
    Session *session = (Session *) (intptr_t) handle;
    session->env = env;
    session->last_error[0] = '\0';
    return session;
}

JNIEXPORT jlong JNICALL
Java_com_fivedlink_app_CameraSession_openNative(JNIEnv *env, jobject frontend, jint fd,
                                              jint product, jstring native_dir, jstring files_dir) {
    Session *session = calloc(1, sizeof(*session));
    if (!session) {
        jclass oom = (*env)->FindClass(env, "java/lang/OutOfMemoryError");
        if (oom)
            (*env)->ThrowNew(env, oom, "Allocating camera session");
        return 0;
    }
    session->env = env;
    session->log_id = -1;
    session->frontend = (*env)->NewGlobalRef(env, frontend);
    jclass type = (*env)->GetObjectClass(env, frontend);
    if (type)
        session->log_method = (*env)->GetMethodID(env, type, "onNativeLog", "(Ljava/lang/String;)V");
    if (!session->frontend || !session->log_method) {
        close_session(session);
        return 0;
    }

    CameraAbilitiesList *abilities = NULL;
    GPPortInfoList *ports = NULL;
    CameraAbilities ability;
    GPPortInfo port;
    int index;
    int result;
    const char *stage = "Creating libgphoto2 context";
    const char *model = product == 0x3101
        ? "Canon EOS 5D (normal mode)" : "Canon EOS 5D (PTP mode)";
    const char *directory = (*env)->GetStringUTFChars(env, native_dir, NULL);
    if (!directory) {
        close_session(session);
        return 0;
    }

    const char *settings_dir = (*env)->GetStringUTFChars(env, files_dir, NULL);
    if (!settings_dir) {
        (*env)->ReleaseStringUTFChars(env, native_dir, directory);
        close_session(session);
        return 0;
    }
    int settings_result = setenv("GPHOTO2_ANDROID_HOME", settings_dir, 1);
    (*env)->ReleaseStringUTFChars(env, files_dir, settings_dir);
    if (settings_result != 0) {
        stage = "Setting private camera settings directory";
        result = GP_ERROR_OS_FAILURE;
        goto failed;
    }
    session->context = gp_context_new();
    if (!session->context) {
        result = GP_ERROR_NO_MEMORY;
        goto failed;
    }
    gp_context_set_error_func(session->context, context_error, session);
    session->log_id = gp_log_add_func(GP_LOG_DEBUG, driver_log, session);

#define CHECK(label, expression) do { \
    stage = (label); \
    session->last_error[0] = '\0'; \
    result = (expression); \
    if (result < GP_OK) goto failed; \
} while (0)

    if (product != 0x3101 && product != 0x3102) {
        stage = "Selecting Canon EOS 5D USB mode";
        result = GP_ERROR_MODEL_NOT_FOUND;
        goto failed;
    }
    CHECK("Creating camera", gp_camera_new(&session->camera));
    CHECK("Creating driver list", gp_abilities_list_new(&abilities));
    CHECK("Loading bundled camera drivers", gp_abilities_list_load_dir(abilities, directory, session->context));
    CHECK("Selecting EOS 5D camlib", index = gp_abilities_list_lookup_model(abilities, model));
    CHECK("Reading EOS 5D driver abilities", gp_abilities_list_get_abilities(abilities, index, &ability));
    if (ability.usb_vendor != 0x04a9 || ability.usb_product != product) {
        stage = "Verifying driver USB identity";
        result = GP_ERROR_MODEL_NOT_FOUND;
        goto failed;
    }
    CHECK("Applying EOS 5D driver", gp_camera_set_abilities(session->camera, ability));
    ui_log(session, product == 0x3101 ? "Driver selected: legacy Canon (canon)"
                                      : "Driver selected: Canon PTP (ptp2)");

    CHECK("Creating USB port list", gp_port_info_list_new(&ports));
    if (setenv("IOLIBS", directory, 1) != 0) {
        stage = "Setting USB backend directory";
        result = GP_ERROR_OS_FAILURE;
        goto failed;
    }
    CHECK("Loading bundled libusb backend", gp_port_info_list_load(ports));
    char path[64];
    snprintf(path, sizeof(path), "usb:fd=%d", fd);
    CHECK("Selecting Android USB Host descriptor", index = gp_port_info_list_lookup_path(ports, path));
    CHECK("Reading Android USB port info", gp_port_info_list_get_info(ports, index, &port));
    CHECK("Configuring libusb transport", gp_camera_set_port_info(session->camera, port));
    CHECK("Camera handshake (gp_camera_init)", gp_camera_init(session->camera, session->context));
    session->initialized = 1;
    session->product_id = product;
    ui_log(session, "Camera protocol handshake succeeded");

    gp_port_info_list_free(ports);
    gp_abilities_list_free(abilities);
    (*env)->ReleaseStringUTFChars(env, native_dir, directory);
    return (jlong) (intptr_t) session;

failed:
    fail(session, stage, result);
    if (ports)
        gp_port_info_list_free(ports);
    if (abilities)
        gp_abilities_list_free(abilities);
    (*env)->ReleaseStringUTFChars(env, native_dir, directory);
    close_session(session);
    return 0;
#undef CHECK
}

static int is_jpeg(const char *name) {
    const char *extension = strrchr(name, '.');
    return extension && (!strcasecmp(extension, ".jpg") || !strcasecmp(extension, ".jpeg"));
}

static int is_raw(const char *name) {
    const char *extension = strrchr(name, '.');
    return extension && !strcasecmp(extension, ".cr2");
}

static int join_path(char path[PATH_CAPACITY], const char *folder, const char *name) {
    if (!*name || strchr(name, '/') || !strcmp(name, ".") || !strcmp(name, ".."))
        return GP_ERROR_CORRUPTED_DATA;
    int written = snprintf(path, PATH_CAPACITY, "%s%s%s", folder,
                           !strcmp(folder, "/") ? "" : "/", name);
    return written >= 0 && written < PATH_CAPACITY ? GP_OK : GP_ERROR_FIXED_LIMIT_EXCEEDED;
}

static int scan_folder(Session *session, const char *folder, CameraList *photos, int depth, int dcim,
                       int include_raw) {
    CameraList *entries = NULL;
    int result = gp_list_new(&entries);
    if (result < GP_OK)
        return result;

    if (dcim) {
        result = gp_camera_folder_list_files(session->camera, folder, entries, session->context);
        if (result < GP_OK)
            goto done;
        int count = gp_list_count(entries);
        for (int i = 0; i < count; ++i) {
            const char *name;
            gp_list_get_name(entries, i, &name);
            if (!is_jpeg(name) && !(include_raw && is_raw(name)))
                continue;
            char path[PATH_CAPACITY];
            result = join_path(path, folder, name);
            if (result < GP_OK)
                goto done;
            result = gp_list_append(photos, path, NULL);
            if (result < GP_OK)
                goto done;
        }
    }

    if (depth >= 5)
        goto done;

    result = gp_camera_folder_list_folders(session->camera, folder, entries, session->context);
    if (result < GP_OK)
        goto done;
    int count = gp_list_count(entries);
    for (int i = 0; i < count; ++i) {
        const char *name;
        gp_list_get_name(entries, i, &name);
        int child_dcim = dcim || !strcasecmp(name, "DCIM");
        if (!child_dcim && !(depth == 0 && !strncmp(name, "store_", 6)))
            continue;
        char child[PATH_CAPACITY];
        result = join_path(child, folder, name);
        if (result < GP_OK)
            goto done;
        result = scan_folder(session, child, photos, depth + 1, child_dcim, include_raw);
        if (result < GP_OK)
            goto done;
    }

done:
    gp_list_free(entries);
    return result;
}

JNIEXPORT jlongArray JNICALL
Java_com_fivedlink_app_CameraSession_telemetryNative(JNIEnv *env, jobject frontend, jlong handle,
                                                     jboolean legacy_canon) {
    (void) frontend;
    Session *session = get_session(env, handle);
    jlong values[] = {-1, -1, 0};
    CameraStorageInformation *volumes = NULL;
    int count = 0;
    int result = gp_camera_get_storageinfo(session->camera, &volumes, &count, session->context);
    if (result >= GP_OK && count == 1 && volumes) {
        const CameraStorageInformation *volume = &volumes[0];
        unsigned int required = GP_STORAGEINFO_MAXCAPACITY | GP_STORAGEINFO_FREESPACEKBYTES;
        if ((volume->fields & required) == required && volume->capacitykbytes > 0
                && volume->capacitykbytes <= INT64_MAX / 1024
                && volume->freekbytes <= volume->capacitykbytes) {
            values[0] = (jlong) (volume->capacitykbytes * 1024);
            values[1] = (jlong) (volume->freekbytes * 1024);
        }
    }
    free(volumes);

    if (legacy_canon) {
        CameraWidget *battery = NULL;
        result = gp_camera_get_single_config(session->camera, "batterycondition", &battery, session->context);
        if (result >= GP_OK && battery) {
            const char *condition = NULL;
            if (gp_widget_get_value(battery, &condition) >= GP_OK && condition) {
                if (!strcmp(condition, "ok"))
                    values[2] = 1;
                else if (!strcmp(condition, "low"))
                    values[2] = 2;
                else if (!strcmp(condition, "external"))
                    values[2] = 3;
            }
        }
        if (battery)
            gp_widget_free(battery);
    }
    jlongArray data = (*env)->NewLongArray(env, 3);
    if (data)
        (*env)->SetLongArrayRegion(env, data, 0, 3, values);
    return data;
}

JNIEXPORT jobjectArray JNICALL
Java_com_fivedlink_app_CameraSession_scanNative(JNIEnv *env, jobject frontend, jlong handle,
                                                jboolean include_raw) {
    (void) frontend;
    Session *session = get_session(env, handle);
    CameraList *photos = NULL;
    int result = gp_list_new(&photos);
    if (result >= GP_OK)
        result = gp_filesystem_reset(session->camera->fs);
    if (result >= GP_OK)
        result = scan_folder(session, "/", photos, 0, 0, include_raw);

    jobjectArray array = NULL;
    if (result < GP_OK) {
        fail(session, "Listing camera storage / DCIM", result);
    } else {
        int count = gp_list_count(photos);
        jclass string_class = (*env)->FindClass(env, "java/lang/String");
        if (string_class)
            array = (*env)->NewObjectArray(env, count, string_class, NULL);
        for (int i = 0; array && i < count; ++i) {
            const char *name;
            gp_list_get_name(photos, i, &name);
            jstring path = (*env)->NewStringUTF(env, name);
            if (!path)
                break;
            (*env)->SetObjectArrayElement(env, array, i, path);
            (*env)->DeleteLocalRef(env, path);
            if ((*env)->ExceptionCheck(env))
                break;
        }
    }
    if (photos)
        gp_list_free(photos);
    return array;
}

JNIEXPORT jstring JNICALL
Java_com_fivedlink_app_CameraSession_captureToCardNative(JNIEnv *env, jobject frontend, jlong handle) {
    (void) frontend;
    Session *session = get_session(env, handle);
    if (session->product_id != 0x3101) {
        fail(session, "Remote shutter requires EOS 5D PC Connect", GP_ERROR_NOT_SUPPORTED);
        return NULL;
    }

    CameraFilePath entry = {0};
    int result = gp_camera_capture(session->camera, GP_CAPTURE_IMAGE, &entry, session->context);
    if (result < GP_OK) {
        fail(session, "Remote shutter", result);
        return NULL;
    }
    char path[PATH_CAPACITY];
    if (entry.folder[0] == '/' && memchr(entry.folder, '\0', sizeof(entry.folder))
            && memchr(entry.name, '\0', sizeof(entry.name)) && (is_jpeg(entry.name) || is_raw(entry.name))
            && join_path(path, entry.folder, entry.name) >= GP_OK) {
        return (*env)->NewStringUTF(env, path);
    }
    return (*env)->NewStringUTF(env, "");
}

JNIEXPORT jstring JNICALL
Java_com_fivedlink_app_CameraSession_waitNative(JNIEnv *env, jobject frontend, jlong handle, jint timeout) {
    (void) frontend;
    Session *session = get_session(env, handle);
    CameraEventType type = GP_EVENT_UNKNOWN;
    void *data = NULL;
    int result = gp_camera_wait_for_event(session->camera, timeout, &type, &data, session->context);
    jstring photo = NULL;
    if (result < GP_OK && result != GP_ERROR_TIMEOUT) {
        fail(session, "Waiting for camera event", result);
    } else if (type == GP_EVENT_FILE_ADDED) {
        CameraFilePath *entry = data;
        char path[PATH_CAPACITY];
        if (entry && (is_jpeg(entry->name) || is_raw(entry->name))
                && join_path(path, entry->folder, entry->name) >= GP_OK) {
            char message[PATH_CAPACITY + 40];
            snprintf(message, sizeof(message), "Camera reported a new file: %s", path);
            ui_log(session, message);
            photo = (*env)->NewStringUTF(env, path);
        } else {
            ui_log(session, "Camera reported a file without a supported image path");
            photo = (*env)->NewStringUTF(env, "");
        }
    } else if (type == GP_EVENT_CAPTURE_COMPLETE) {
        photo = (*env)->NewStringUTF(env, "");
    } else if (type == GP_EVENT_UNKNOWN && data && result >= GP_OK) {
        /* Recovery in Java groups repeated unresolved interrupts and logs the card checks. */
        if (!strcmp(data, "Failed to get added filename?"))
            photo = (*env)->NewStringUTF(env, "");
        else
            ui_log(session, data);
    }
    free(data);
    return photo;
}

JNIEXPORT void JNICALL
Java_com_fivedlink_app_CameraSession_downloadNative(JNIEnv *env, jobject frontend, jlong handle,
                                                   jstring camera_path, jstring local_path,
                                                   jboolean embedded_preview) {
    (void) frontend;
    Session *session = get_session(env, handle);
    const char *source = (*env)->GetStringUTFChars(env, camera_path, NULL);
    if (!source)
        return;
    const char *destination = (*env)->GetStringUTFChars(env, local_path, NULL);
    if (!destination) {
        (*env)->ReleaseStringUTFChars(env, camera_path, source);
        return;
    }

    CameraFile *file = NULL;
    CameraFileInfo info = {0};
    char folder[PATH_CAPACITY];
    const char *name = strrchr(source, '/');
    int result = GP_ERROR_BAD_PARAMETERS;
    const char *stage = "Validating image path";
    if (!name || (!is_jpeg(name + 1) && !is_raw(name + 1)) ||
            (embedded_preview && !is_jpeg(name + 1)) || (size_t) (name - source) >= sizeof(folder))
        goto done;
    if (name == source) {
        strcpy(folder, "/");
    } else {
        memcpy(folder, source, name - source);
        folder[name - source] = '\0';
    }
    ++name;

    if (!embedded_preview) {
        stage = "Reading image metadata";
        result = gp_camera_file_get_info(session->camera, folder, name, &info, session->context);
        if (result < GP_OK)
            goto done;
        stage = "Checking image size (32 MiB limit)";
        if (!(info.file.fields & GP_FILE_INFO_SIZE) || !info.file.size || info.file.size > JPEG_LIMIT) {
            result = GP_ERROR_FIXED_LIMIT_EXCEEDED;
            goto done;
        }
    }
    stage = "Opening temporary preview file";
    int output = open(destination, O_WRONLY | O_TRUNC | O_CLOEXEC);
    if (output < 0) {
        result = GP_ERROR_IO_WRITE;
        goto done;
    }
    result = gp_file_new_from_fd(&file, output);
    if (result < GP_OK) {
        close(output);
        goto done;
    }
    stage = embedded_preview ? "Downloading JPEG thumbnail" : "Downloading image";
    session->reading_thumbnail = embedded_preview;
    result = gp_camera_file_get(session->camera, folder, name,
                                embedded_preview ? GP_FILE_TYPE_PREVIEW : GP_FILE_TYPE_NORMAL,
                                file, session->context);
    session->reading_thumbnail = 0;

done:
    if (file)
        gp_file_unref(file);
    (*env)->ReleaseStringUTFChars(env, local_path, destination);
    (*env)->ReleaseStringUTFChars(env, camera_path, source);
    if (result < GP_OK)
        fail(session, stage, result);
}

JNIEXPORT void JNICALL
Java_com_fivedlink_app_CameraSession_deleteCameraFileNative(JNIEnv *env, jobject frontend, jlong handle,
                                                     jstring camera_path) {
    (void) frontend;
    Session *session = get_session(env, handle);
    const char *path = (*env)->GetStringUTFChars(env, camera_path, NULL);
    if (!path)
        return;
    const char *separator = strrchr(path, '/');
    const char *stage = "Validating camera file delete path";
    int result = GP_ERROR_BAD_PARAMETERS;
    // The legacy driver's destination buffer is 300 bytes. Keep the whole folder in range.
    char folder[240];
    if (*path == '/' && separator && (is_jpeg(separator + 1) || is_raw(separator + 1)) &&
            (size_t) (separator - path) < sizeof(folder) && !strchr(path, '\\') &&
            !strstr(path, "//") && !strstr(path, "/./") && !strstr(path, "/../")) {
        if (separator == path) {
            strcpy(folder, "/");
        } else {
            size_t length = (size_t) (separator - path);
            memcpy(folder, path, length);
            folder[length] = '\0';
        }
        CameraFileInfo info = {0};
        stage = "Checking camera file permissions";
        result = gp_camera_file_get_info(session->camera, folder, separator + 1, &info, session->context);
        if (result >= GP_OK) {
            if ((info.file.fields & GP_FILE_INFO_PERMISSIONS) &&
                    !(info.file.permissions & GP_FILE_PERM_DELETE)) {
                stage = "Camera file is protected";
                result = GP_ERROR_NOT_SUPPORTED;
            } else {
                stage = "Deleting camera file from CF card";
                result = gp_camera_file_delete(session->camera, folder, separator + 1, session->context);
            }
        }
    }
    (*env)->ReleaseStringUTFChars(env, camera_path, path);
    if (result < GP_OK)
        fail(session, stage, result);
}

JNIEXPORT void JNICALL
Java_com_fivedlink_app_CameraSession_closeNative(JNIEnv *env, jobject frontend, jlong handle) {
    (void) frontend;
    close_session(get_session(env, handle));
}
