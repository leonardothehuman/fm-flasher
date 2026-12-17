package com.leonardothehuman.flashmasta_flasher

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager

val UsbDevice.integrated get() = productId == 0x4256
val UsbDevice.supported get() = vendorId == 0x20A0 && (integrated || productId == 0x4178)
val UsbDevice.label get() = if (integrated) "Neo Geo USB Flash Masta" else "Neo Geo Link Masta"

private class UsbPort(
    private val connection: UsbDeviceConnection,
    private val input: UsbEndpoint,
    private val output: UsbEndpoint
) : PacketPort {
    override fun send(data: ByteArray, offset: Int) = transfer(output, data, offset)
    override fun receive(data: ByteArray, offset: Int) = transfer(input, data, offset)

    private fun transfer(endpoint: UsbEndpoint, data: ByteArray, offset: Int) {
        val count = connection.bulkTransfer(endpoint, data, offset, 64, 2000)
        check(count == 64) { "USB transfer failed ($count of 64 bytes). Reconnect the device." }
    }
}

@Synchronized
fun <T> UsbManager.connect(device: UsbDevice, task: (LinkMasta) -> T): T {
    require(device.supported && hasPermission(device)) { "USB access unavailable." }
    val config = (0 until device.configurationCount).map(device::getConfiguration).first { it.id == 1 }
    val usbInterface = (0 until config.interfaceCount).map(config::getInterface)
        .first { it.id == 0 && it.alternateSetting == 0 }
    val endpoints = (0 until usbInterface.endpointCount).map(usbInterface::getEndpoint)
    fun endpoint(address: Int) = endpoints.firstOrNull {
        it.address == address && it.type == UsbConstants.USB_ENDPOINT_XFER_BULK
    } ?: error("Missing USB endpoint 0x${address.toString(16)}.")

    val connection = openDevice(device) ?: error("Could not open USB device.")
    try {
        if (device.configurationCount > 1) check(connection.setConfiguration(config)) { "USB configuration failed." }
        check(connection.claimInterface(usbInterface, true)) { "USB interface is busy." }
        try {
            return task(LinkMasta(UsbPort(connection, endpoint(0x81), endpoint(0x02))))
        } finally {
            connection.releaseInterface(usbInterface)
        }
    } finally {
        connection.close()
    }
}
