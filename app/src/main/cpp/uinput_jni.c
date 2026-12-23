#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define UINPUT_DEVICE_PATH "/dev/uinput"
#define FARRA_VENDOR_ID 0x18D1
#define FARRA_MOUSE_PRODUCT_ID 0x4E11
#define FARRA_KEYBOARD_PRODUCT_ID 0x4E12
#define BATCH_STACK_CAP 64

static void set_error(JNIEnv *env, jobjectArray error_out, const char *step, int err_no) {
    if (error_out == NULL || (*env)->GetArrayLength(env, error_out) < 1) {
        return;
    }
    char buf[256];
    snprintf(buf, sizeof(buf), "%s: %s (errno=%d)", step, strerror(err_no), err_no);
    jstring msg = (*env)->NewStringUTF(env, buf);
    if (msg != NULL) {
        (*env)->SetObjectArrayElement(env, error_out, 0, msg);
        (*env)->DeleteLocalRef(env, msg);
    }
}

static int ioctl_int(int fd, unsigned long req, int val) {
    int rc;
    do {
        rc = ioctl(fd, req, val);
    } while (rc < 0 && errno == EINTR);
    return rc;
}

static int ioctl_ptr(int fd, unsigned long req, const void *arg) {
    int rc;
    do {
        rc = ioctl(fd, req, arg);
    } while (rc < 0 && errno == EINTR);
    return rc;
}

static int ioctl_void(int fd, unsigned long req) {
    int rc;
    do {
        rc = ioctl(fd, req);
    } while (rc < 0 && errno == EINTR);
    return rc;
}

static int open_uinput(JNIEnv *env, jobjectArray error_out, int flags) {
    int fd;
    do {
        fd = open(UINPUT_DEVICE_PATH, flags | O_NONBLOCK);
    } while (fd < 0 && errno == EINTR);
    if (fd < 0) {
        set_error(env, error_out, "open(/dev/uinput)", errno);
    }
    return fd;
}

static int setup_and_create(
    JNIEnv *env,
    int fd,
    const char *name,
    jint product_id,
    jobjectArray error_out
) {
    struct uinput_setup setup;
    memset(&setup, 0, sizeof(setup));
    setup.id.bustype = BUS_VIRTUAL;
    setup.id.vendor = FARRA_VENDOR_ID;
    setup.id.product = (uint16_t)product_id;
    setup.id.version = 1;
    snprintf(setup.name, sizeof(setup.name), "%s", name);

    if (ioctl_ptr(fd, UI_DEV_SETUP, &setup) < 0) {
        set_error(env, error_out, "UI_DEV_SETUP", errno);
        return -1;
    }
    if (ioctl_void(fd, UI_DEV_CREATE) < 0) {
        set_error(env, error_out, "UI_DEV_CREATE", errno);
        return -1;
    }
    return 0;
}

static int write_events(int fd, const struct input_event *events, size_t count) {
    const uint8_t *ptr = (const uint8_t *)events;
    size_t remaining = count * sizeof(struct input_event);
    while (remaining > 0) {
        ssize_t written = write(fd, ptr, remaining);
        if (written < 0) {
            if (errno == EINTR) {
                continue;
            }
            return errno != 0 ? errno : EIO;
        }
        if (written == 0) {
            return EIO;
        }
        ptr += (size_t)written;
        remaining -= (size_t)written;
    }
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeCreateMouse(
    JNIEnv *env,
    jobject thiz,
    jobjectArray error_out
) {
    (void)thiz;
    int fd = open_uinput(env, error_out, O_WRONLY);
    if (fd < 0) {
        return -1;
    }

    static const int mouse_buttons[] = {
        BTN_LEFT,
        BTN_RIGHT,
        BTN_MIDDLE,
        BTN_SIDE,
        BTN_EXTRA,
    };
    static const int rel_axes[] = {
        REL_X,
        REL_Y,
        REL_WHEEL,
        REL_HWHEEL,
    };

    if (ioctl_int(fd, UI_SET_EVBIT, EV_KEY) < 0 ||
        ioctl_int(fd, UI_SET_EVBIT, EV_REL) < 0 ||
        ioctl_int(fd, UI_SET_EVBIT, EV_SYN) < 0) {
        set_error(env, error_out, "UI_SET_EVBIT(mouse)", errno);
        close(fd);
        return -1;
    }

    for (size_t i = 0; i < sizeof(mouse_buttons) / sizeof(mouse_buttons[0]); i++) {
        if (ioctl_int(fd, UI_SET_KEYBIT, mouse_buttons[i]) < 0) {
            set_error(env, error_out, "UI_SET_KEYBIT(mouse)", errno);
            close(fd);
            return -1;
        }
    }

    for (size_t i = 0; i < sizeof(rel_axes) / sizeof(rel_axes[0]); i++) {
        if (ioctl_int(fd, UI_SET_RELBIT, rel_axes[i]) < 0) {
            set_error(env, error_out, "UI_SET_RELBIT(mouse)", errno);
            close(fd);
            return -1;
        }
    }

    if (setup_and_create(env, fd, "Farra Virtual Mouse", FARRA_MOUSE_PRODUCT_ID, error_out) < 0) {
        close(fd);
        return -1;
    }

    return fd;
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeCreateKeyboard(
    JNIEnv *env,
    jobject thiz,
    jintArray linux_key_codes,
    jobjectArray error_out
) {
    (void)thiz;
    if (linux_key_codes == NULL) {
        set_error(env, error_out, "nativeCreateKeyboard(null)", EINVAL);
        return -1;
    }

    int fd = open_uinput(env, error_out, O_RDWR);
    if (fd < 0) {
        return -1;
    }

    if (ioctl_int(fd, UI_SET_EVBIT, EV_KEY) < 0 ||
        ioctl_int(fd, UI_SET_EVBIT, EV_SYN) < 0 ||
        ioctl_int(fd, UI_SET_EVBIT, EV_LED) < 0) {
        set_error(env, error_out, "UI_SET_EVBIT(keyboard)", errno);
        close(fd);
        return -1;
    }

    static const int led_bits[] = {LED_NUML, LED_CAPSL, LED_SCROLLL};
    for (size_t i = 0; i < sizeof(led_bits) / sizeof(led_bits[0]); i++) {
        if (ioctl_int(fd, UI_SET_LEDBIT, led_bits[i]) < 0) {
            set_error(env, error_out, "UI_SET_LEDBIT(keyboard)", errno);
            close(fd);
            return -1;
        }
    }

    jsize len = (*env)->GetArrayLength(env, linux_key_codes);
    jint *codes = (*env)->GetIntArrayElements(env, linux_key_codes, NULL);
    if (codes == NULL) {
        set_error(env, error_out, "GetIntArrayElements", ENOMEM);
        close(fd);
        return -1;
    }

    for (jsize i = 0; i < len; i++) {
        if (ioctl_int(fd, UI_SET_KEYBIT, (int)codes[i]) < 0) {
            int err = errno;
            (*env)->ReleaseIntArrayElements(env, linux_key_codes, codes, JNI_ABORT);
            set_error(env, error_out, "UI_SET_KEYBIT(keyboard)", err);
            close(fd);
            return -1;
        }
    }
    (*env)->ReleaseIntArrayElements(env, linux_key_codes, codes, JNI_ABORT);

    if (setup_and_create(env, fd, "Farra Virtual Keyboard", FARRA_KEYBOARD_PRODUCT_ID, error_out) < 0) {
        close(fd);
        return -1;
    }

    return fd;
}

JNIEXPORT void JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeDestroyDevice(
    JNIEnv *env,
    jobject thiz,
    jint fd
) {
    (void)env;
    (void)thiz;
    if (fd < 0) {
        return;
    }
    ioctl_void(fd, UI_DEV_DESTROY);
    close(fd);
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeEmitMove(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jint dx,
    jint dy
) {
    (void)env;
    (void)thiz;
    if (fd < 0) {
        return EBADF;
    }
    if (dx == 0 && dy == 0) {
        return 0;
    }

    struct input_event events[3];
    memset(events, 0, sizeof(events));
    size_t count = 0;

    if (dx != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_X;
        events[count].value = dx;
        count++;
    }
    if (dy != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_Y;
        events[count].value = dy;
        count++;
    }
    events[count].type = EV_SYN;
    events[count].code = SYN_REPORT;
    events[count].value = 0;
    count++;

    return write_events(fd, events, count);
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeEmitScroll(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jint vertical,
    jint horizontal
) {
    (void)env;
    (void)thiz;
    if (fd < 0) {
        return EBADF;
    }
    if (vertical == 0 && horizontal == 0) {
        return 0;
    }

    struct input_event events[3];
    memset(events, 0, sizeof(events));
    size_t count = 0;

    if (vertical != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_WHEEL;
        events[count].value = vertical;
        count++;
    }
    if (horizontal != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_HWHEEL;
        events[count].value = horizontal;
        count++;
    }
    events[count].type = EV_SYN;
    events[count].code = SYN_REPORT;
    events[count].value = 0;
    count++;

    return write_events(fd, events, count);
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeEmitKeyEvents(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jintArray codes_arr,
    jintArray values_arr
) {
    (void)thiz;
    if (fd < 0) {
        return EBADF;
    }
    if (codes_arr == NULL || values_arr == NULL) {
        return EINVAL;
    }

    jsize len = (*env)->GetArrayLength(env, codes_arr);
    if (len != (*env)->GetArrayLength(env, values_arr)) {
        return EINVAL;
    }
    if (len == 0) {
        return 0;
    }

    jint *codes = (*env)->GetIntArrayElements(env, codes_arr, NULL);
    jint *values = (*env)->GetIntArrayElements(env, values_arr, NULL);
    if (codes == NULL || values == NULL) {
        if (codes != NULL) {
            (*env)->ReleaseIntArrayElements(env, codes_arr, codes, JNI_ABORT);
        }
        if (values != NULL) {
            (*env)->ReleaseIntArrayElements(env, values_arr, values, JNI_ABORT);
        }
        return ENOMEM;
    }

    struct input_event events[BATCH_STACK_CAP + 1];
    jsize offset = 0;
    int err = 0;

    while (offset < len) {
        jsize chunk = len - offset;
        if (chunk > BATCH_STACK_CAP) {
            chunk = BATCH_STACK_CAP;
        }
        memset(events, 0, (size_t)(chunk + 1) * sizeof(struct input_event));
        for (jsize i = 0; i < chunk; i++) {
            events[i].type = EV_KEY;
            events[i].code = (uint16_t)codes[offset + i];
            events[i].value = values[offset + i];
        }
        events[chunk].type = EV_SYN;
        events[chunk].code = SYN_REPORT;
        events[chunk].value = 0;

        err = write_events(fd, events, (size_t)(chunk + 1));
        if (err != 0) {
            break;
        }
        offset += chunk;
    }

    (*env)->ReleaseIntArrayElements(env, codes_arr, codes, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, values_arr, values, JNI_ABORT);
    return err;
}

JNIEXPORT jint JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeReadEvents(
    JNIEnv *env,
    jobject thiz,
    jint fd,
    jint timeout_ms,
    jintArray out_arr
) {
    (void)thiz;
    if (fd < 0) {
        return -EBADF;
    }
    jsize capacity = out_arr == NULL ? 0 : (*env)->GetArrayLength(env, out_arr) / 3;
    if (capacity <= 0) {
        return -EINVAL;
    }
    if (capacity > BATCH_STACK_CAP) {
        capacity = BATCH_STACK_CAP;
    }

    struct pollfd pfd = {.fd = fd, .events = POLLIN, .revents = 0};
    int pr;
    do {
        pr = poll(&pfd, 1, timeout_ms);
    } while (pr < 0 && errno == EINTR);
    if (pr < 0) {
        return -errno;
    }
    if (pr == 0) {
        return 0;
    }
    if ((pfd.revents & (POLLERR | POLLHUP | POLLNVAL)) != 0 && (pfd.revents & POLLIN) == 0) {
        return -EIO;
    }

    struct input_event events[BATCH_STACK_CAP];
    ssize_t n;
    do {
        n = read(fd, events, (size_t)capacity * sizeof(struct input_event));
    } while (n < 0 && errno == EINTR);
    if (n < 0) {
        return errno == EAGAIN ? 0 : -errno;
    }

    jint count = (jint)((size_t)n / sizeof(struct input_event));
    jint packed[BATCH_STACK_CAP * 3];
    for (jint i = 0; i < count; i++) {
        packed[i * 3] = events[i].type;
        packed[i * 3 + 1] = events[i].code;
        packed[i * 3 + 2] = events[i].value;
    }
    (*env)->SetIntArrayRegion(env, out_arr, 0, count * 3, packed);
    return count;
}

JNIEXPORT jstring JNICALL
Java_com_thedonmoose_farra_uinput_UinputNative_nativeErrorString(
    JNIEnv *env,
    jobject thiz,
    jint err_no
) {
    (void)thiz;
    char buf[160];
    snprintf(buf, sizeof(buf), "%s (errno=%d)", strerror(err_no), err_no);
    return (*env)->NewStringUTF(env, buf);
}
