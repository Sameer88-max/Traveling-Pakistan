
package com.travelingpakistan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

private const val OWNER_EMAIL = "tzindahai15@gmail.com"

private val auth get() = FirebaseAuth.getInstance()
private val db get() = FirebaseFirestore.getInstance()

private val Blue = Color(0xFF245FE5)
private val Navy = Color(0xFF101A35)
private val Green = Color(0xFF138A52)
private val Red = Color(0xFFCF3030)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TravelingPakistanApp()
        }
    }
}

private data class RouteItem(
    val id: String,
    val from: String,
    val to: String,
    val vehicle: String,
    val seat: String,
    val fare: Double,
    val active: Boolean
)

private data class DriverItem(
    val uid: String,
    val name: String,
    val phone: String,
    val vehicle: String,
    val status: String,
    val driverStatus: String
)

private data class BookingItem(
    val id: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val driverId: String,
    val driverName: String,
    val driverPhone: String,
    val routeId: String,
    val from: String,
    val to: String,
    val vehicle: String,
    val seat: String,
    val fare: Double,
    val status: String,
    val rating: Long
)

private fun com.google.firebase.firestore.DocumentSnapshot.toBooking(): BookingItem {
    return BookingItem(
        id = id,
        customerId = getString("customerId") ?: "",
        customerName = getString("customerName") ?: "",
        customerPhone = getString("customerPhone") ?: "",
        driverId = getString("driverId") ?: "",
        driverName = getString("driverName") ?: "",
        driverPhone = getString("driverPhone") ?: "",
        routeId = getString("routeId") ?: "",
        from = getString("from") ?: "",
        to = getString("to") ?: "",
        vehicle = getString("vehicle") ?: "",
        seat = getString("seat") ?: "",
        fare = getDouble("fare") ?: 0.0,
        status = getString("status") ?: "pending",
        rating = getLong("rating") ?: 0L
    )
}

private fun com.google.firebase.firestore.DocumentSnapshot.toRoute(): RouteItem {
    return RouteItem(
        id = id,
        from = getString("from") ?: "",
        to = getString("to") ?: "",
        vehicle = getString("vehicle") ?: "",
        seat = getString("seat") ?: "",
        fare = getDouble("fare") ?: 0.0,
        active = getBoolean("active") ?: true
    )
}

private fun com.google.firebase.firestore.DocumentSnapshot.toDriver(): DriverItem {
    return DriverItem(
        uid = id,
        name = getString("name") ?: "",
        phone = getString("phone") ?: "",
        vehicle = getString("vehicle") ?: "",
        status = getString("status") ?: "Offline",
        driverStatus = getString("driverStatus") ?: "pending"
    )
}

@Composable
private fun TravelingPakistanApp() {
    var screen by remember { mutableStateOf("login") }
    var message by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf("") }
    var userPhone by remember { mutableStateOf("") }

    var routes by remember { mutableStateOf(emptyList<RouteItem>()) }
    var bookings by remember { mutableStateOf(emptyList<BookingItem>()) }
    var drivers by remember { mutableStateOf(emptyList<DriverItem>()) }

    var listener by remember { mutableStateOf<ListenerRegistration?>(null) }

    fun logout() {
        listener?.remove()
        listener = null
        auth.signOut()
        screen = "login"
        message = ""
        routes = emptyList()
        bookings = emptyList()
        drivers = emptyList()
    }

    fun loadAccount() {
        val user = auth.currentUser ?: return
        val email = user.email?.trim()?.lowercase() ?: ""

        if (email == OWNER_EMAIL) {
            user.reload().addOnSuccessListener {
                if (auth.currentUser?.isEmailVerified == true) {
                    screen = "admin"
                } else {
                    message = "Owner email verification required."
                    auth.signOut()
                    screen = "login"
                }
            }.addOnFailureListener {
                message = it.localizedMessage ?: "Owner verification failed."
                auth.signOut()
            }
            return
        }

        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    message = "User profile not found."
                    auth.signOut()
                    screen = "login"
                    return@addOnSuccessListener
                }

                val role = doc.getString("role") ?: ""
                val accountStatus = doc.getString("accountStatus") ?: "active"

                if (accountStatus != "active") {
                    message = "Your account is suspended."
                    auth.signOut()
                    screen = "login"
                    return@addOnSuccessListener
                }

                userName = doc.getString("name") ?: "User"
                userPhone = doc.getString("phone") ?: ""

                when (role) {
                    "customer" -> screen = "customer"
                    "driver" -> {
                        if (doc.getString("driverStatus") == "approved") {
                            screen = "driver"
                        } else {
                            screen = "pending"
                        }
                    }
                    else -> {
                        message = "Unauthorized account."
                        auth.signOut()
                        screen = "login"
                    }
                }
            }
            .addOnFailureListener {
                message = it.localizedMessage ?: "Account could not load."
            }
    }

    DisposableEffect(screen, auth.currentUser?.uid) {
        listener?.remove()
        listener = null

        val uid = auth.currentUser?.uid

        listener = when (screen) {
            "customer" -> if (uid != null) {
                db.collection("routes")
                    .whereEqualTo("active", true)
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Routes error."
                        }
                        routes = snap?.documents?.map { it.toRoute() } ?: emptyList()
                    }

                db.collection("bookings")
                    .whereEqualTo("customerId", uid)
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Bookings error."
                        }
                        bookings = snap?.documents?.map { it.toBooking() } ?: emptyList()
                    }
            } else null

            "driver" -> if (uid != null) {
                db.collection("bookings")
                    .whereEqualTo("status", "pending")
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Requests error."
                        }
                        val pending = snap?.documents?.map { it.toBooking() } ?: emptyList()

                        db.collection("bookings")
                            .whereEqualTo("driverId", uid)
                            .get()
                            .addOnSuccessListener { mine ->
                                val accepted = mine.documents.map { it.toBooking() }
                                bookings = (pending + accepted).distinctBy { it.id }
                            }
                    }
            } else null

            "admin" -> {
                db.collection("driverApplications")
                    .whereEqualTo("status", "pending")
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Driver applications error."
                        }
                        drivers = snap?.documents?.map { it.toDriver() } ?: emptyList()
                    }

                db.collection("bookings")
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Admin bookings error."
                        }
                        bookings = snap?.documents?.map { it.toBooking() } ?: emptyList()
                    }

                db.collection("routes")
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            message = error.localizedMessage ?: "Routes error."
                        }
                        routes = snap?.documents?.map { it.toRoute() } ?: emptyList()
                    }
            }

            else -> null
        }

        onDispose {
            listener?.remove()
            listener = null
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(primary = Blue)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF3F6FC)
        ) {
            when (screen) {
                "login" -> LoginPage(
                    message = message,
                    onLogin = { email, password ->
                        auth.signInWithEmailAndPassword(email.trim(), password)
                            .addOnSuccessListener { loadAccount() }
                            .addOnFailureListener {
                                message = it.localizedMessage ?: "Login failed."
                            }
                    },
                    onRegister = { name, phone, email, password, role, vehicle ->
                        if (email.trim().equals(OWNER_EMAIL, true)) {
                            message = "Owner account cannot register here."
                            return@LoginPage
                        }

                        auth.createUserWithEmailAndPassword(email.trim(), password)
                            .addOnSuccessListener { result ->
                                val user = result.user ?: return@addOnSuccessListener

                                val profile = hashMapOf<String, Any>(
                                    "uid" to user.uid,
                                    "name" to name.trim(),
                                    "phone" to phone.trim(),
                                    "email" to email.trim(),
                                    "role" to role,
                                    "accountStatus" to "active",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )

                                if (role == "driver") {
                                    profile["driverStatus"] = "pending"
                                    profile["status"] = "Offline"
                                    profile["vehicle"] = vehicle
                                }

                                db.collection("users").document(user.uid)
                                    .set(profile)
                                    .addOnSuccessListener {
                                        if (role == "driver") {
                                            db.collection("driverApplications")
                                                .document(user.uid)
                                                .set(
                                                    mapOf(
                                                        "uid" to user.uid,
                                                        "name" to name.trim(),
                                                        "phone" to phone.trim(),
                                                        "vehicle" to vehicle,
                                                        "status" to "pending",
                                                        "createdAt" to FieldValue.serverTimestamp()
                                                    )
                                                )
                                                .addOnSuccessListener {
                                                    user.sendEmailVerification()
                                                    message = "Driver request submitted. Verify email and wait for Owner approval."
                                                    auth.signOut()
                                                }
                                                .addOnFailureListener {
                                                    message = it.localizedMessage ?: "Application failed."
                                                }
                                        } else {
                                            user.sendEmailVerification()
                                            message = "Account created. Verify email, then login."
                                            auth.signOut()
                                        }
                                    }
                                    .addOnFailureListener {
                                        message = it.localizedMessage ?: "Profile save failed."
                                    }
                            }
                            .addOnFailureListener {
                                message = it.localizedMessage ?: "Registration failed."
                            }
                    }
                )

                "pending" -> PendingPage(
                    message = "Your driver application is waiting for Owner approval.",
                    onLogout = { logout() }
                )

                "customer" -> CustomerPage(
                    name = userName,
                    phone = userPhone,
                    routes = routes,
                    bookings = bookings,
                    message = message,
                    onBook = { route ->
                        val user = auth.currentUser ?: return@CustomerPage
                        val data = hashMapOf<String, Any>(
                            "customerId" to user.uid,
                            "customerName" to userName,
                            "customerPhone" to userPhone,
                            "routeId" to route.id,
                            "from" to route.from,
                            "to" to route.to,
                            "vehicle" to route.vehicle,
                            "seat" to route.seat,
                            "fare" to route.fare,
                            "driverId" to "",
                            "driverName" to "",
                            "driverPhone" to "",
                            "status" to "pending",
                            "rating" to 0L,
                            "createdAt" to FieldValue.serverTimestamp()
                        )

                        db.collection("bookings").add(data)
                            .addOnSuccessListener {
                                message = "Booking request submitted."
                            }
                            .addOnFailureListener {
                                message = it.localizedMessage ?: "Booking failed."
                            }
                    },
                    onRate = { booking, rating ->
                        db.collection("bookings").document(booking.id)
                            .update(
                                "rating", rating,
                                "ratedAt", FieldValue.serverTimestamp()
                            )
                            .addOnSuccessListener {
                                db.collection("reviews").add(
                                    mapOf(
                                        "bookingId" to booking.id,
                                        "customerId" to booking.customerId,
                                        "driverId" to booking.driverId,
                                        "rating" to rating,
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                )
                                message = "Thank you for your rating."
                            }
                    },
                    onComplaint = { booking, details ->
                        val user = auth.currentUser ?: return@CustomerPage
                        db.collection("complaints").add(
                            mapOf(
                                "bookingId" to booking.id,
                                "createdBy" to user.uid,
                                "againstUser" to booking.driverId,
                                "details" to details,
                                "status" to "open",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).addOnSuccessListener {
                            message = "Complaint sent to Owner."
                        }
                    },
                    onLogout = { logout() }
                )

                "driver" -> DriverPage(
                    name = userName,
                    phone = userPhone,
                    bookings = bookings,
                    message = message,
                    onStatus = { status ->
                        val uid = auth.currentUser?.uid ?: return@DriverPage
                        db.collection("users").document(uid)
                            .update("status", status)
                            .addOnSuccessListener {
                                message = "Availability updated."
                            }
                    },
                    onAccept = { booking ->
                        val user = auth.currentUser ?: return@DriverPage
                        db.runTransaction { transaction ->
                            val bookingRef = db.collection("bookings").document(booking.id)
                            val driverRef = db.collection("users").document(user.uid)
                            val bookingDoc = transaction.get(bookingRef)
                            val driverDoc = transaction.get(driverRef)

                            check(bookingDoc.getString("status") == "pending") {
                                "This booking is no longer available."
                            }
                            check(driverDoc.getString("driverStatus") == "approved") {
                                "Driver is not approved."
                            }
                            check(driverDoc.getString("accountStatus") == "active") {
                                "Driver account is suspended."
                            }
                            check(driverDoc.getString("status") == "Available") {
                                "Set your status to Available first."
                            }

                            transaction.update(
                                bookingRef,
                                mapOf(
                                    "status" to "accepted",
                                    "driverId" to user.uid,
                                    "driverName" to userName,
                                    "driverPhone" to userPhone,
                                    "acceptedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            transaction.update(driverRef, "status", "On Route")
                        }.addOnFailureListener {
                            message = it.localizedMessage ?: "Could not accept booking."
                        }
                    },
                    onComplete = { booking ->
                        val uid = auth.currentUser?.uid ?: return@DriverPage
                        db.collection("bookings").document(booking.id)
                            .update(
                                "status", "completed",
                                "completedAt", FieldValue.serverTimestamp()
                            )
                            .addOnSuccessListener {
                                db.collection("users").document(uid)
                                    .update("status", "Available")
                                message = "Ride completed."
                            }
                    },
                    onComplaint = { booking, details ->
                        val user = auth.currentUser ?: return@DriverPage
                        db.collection("complaints").add(
                            mapOf(
                                "bookingId" to booking.id,
                                "createdBy" to user.uid,
                                "againstUser" to booking.customerId,
                                "details" to details,
                                "status" to "open",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).addOnSuccessListener {
                            message = "Complaint sent."
                        }
                    },
                    onLogout = { logout() }
                )

                "admin" -> AdminPage(
                    drivers = drivers,
                    bookings = bookings,
                    routes = routes,
                    message = message,
                    onApprove = { driver ->
                        val batch = db.batch()
                        batch.update(
                            db.collection("users").document(driver.uid),
                            "driverStatus", "approved"
                        )
                        batch.update(
                            db.collection("driverApplications").document(driver.uid),
                            "status", "approved"
                        )
                        batch.commit().addOnSuccessListener {
                            message = "Driver approved."
                        }.addOnFailureListener {
                            message = it.localizedMessage ?: "Approval failed."
                        }
                    },
                    onReject = { driver ->
                        val batch = db.batch()
                        batch.update(
                            db.collection("users").document(driver.uid),
                            "driverStatus", "rejected"
                        )
                        batch.update(
                            db.collection("driverApplications").document(driver.uid),
                            "status", "rejected"
                        )
                        batch.commit().addOnSuccessListener {
                            message = "Driver rejected."
                        }
                    },
                    onSuspend = { driver ->
                        db.collection("users").document(driver.uid)
                            .update("accountStatus", "suspended")
                            .addOnSuccessListener {
                                message = "Driver suspended."
                            }
                    },
                    onAddRoute = { from, to, vehicle, seat, fare ->
                        db.collection("routes").add(
                            mapOf(
                                "from" to from,
                                "to" to to,
                                "vehicle" to vehicle,
                                "seat" to seat,
                                "fare" to fare,
                                "active" to true,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).addOnSuccessListener {
                            message = "Route fare added."
                        }.addOnFailureListener {
                            message = it.localizedMessage ?: "Route save failed."
                        }
                    },
                    onDeleteRoute = { route ->
                        db.collection("routes").document(route.id)
                            .delete()
                    },
                    onResolveComplaint = { complaintId ->
                        db.collection("complaints").document(complaintId)
                            .update(
                                "status", "resolved",
                                "resolvedAt", FieldValue.serverTimestamp()
                            )
                    },
                    onLogout = { logout() }
                )
            }
        }
    }
}

@Composable
private fun LoginPage(
    message: String,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, String, String) -> Unit
) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("customer") }
    var vehicle by remember { mutableStateOf("Car") }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("TRAVELING", color = Blue, fontWeight = FontWeight.Bold)
        Text("PAKISTAN", color = Navy, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Text("Your journey, your Pakistan.")
        Spacer(Modifier.height(18.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    if (register) "Create account" else "Login",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                if (register) {
                    OutlinedTextField(
                        name, { name = it },
                        label = { Text("Full name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        phone, { phone = it },
                        label = { Text("Mobile number") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Account type")
                    Row {
                        FilterChip(
                            selected = role == "customer",
                            onClick = { role = "customer" },
                            label = { Text("Customer") }
                        )
                        Spacer(Modifier.width(6.dp))
                        FilterChip(
                            selected = role == "driver",
                            onClick = { role = "driver" },
                            label = { Text("Driver") }
                        )
                    }

                    if (role == "driver") {
                        Text("Vehicle type")
                        Row {
                            listOf("Bike", "Car", "Van").forEach {
                                FilterChip(
                                    selected = vehicle == it,
                                    onClick = { vehicle = it },
                                    label = { Text(it) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    email, { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Password (minimum 6 characters)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (email.isBlank() || password.length < 6) return@Button

                        if (register) {
                            if (name.isBlank() || phone.isBlank()) return@Button
                            onRegister(name, phone, email, password, role, vehicle)
                        } else {
                            onLogin(email, password)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (register) "Register" else "Login")
                }

                TextButton(onClick = { register = !register }) {
                    Text(if (register) "Already registered? Login" else "Create account")
                }

                if (message.isNotBlank()) {
                    Text(message, color = Red)
                }
            }
        }
    }
}

@Composable
private fun PendingPage(
    message: String,
    onLogout: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(25.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Driver Application", fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(message)
        Spacer(Modifier.height(18.dp))
        Button(onClick = onLogout) {
            Text("Logout")
        }
    }
}

@Composable
private fun CustomerPage(
    name: String,
    phone: String,
    routes: List<RouteItem>,
    bookings: List<BookingItem>,
    message: String,
    onBook: (RouteItem) -> Unit,
    onRate: (BookingItem, Long) -> Unit,
    onComplaint: (BookingItem, String) -> Unit,
    onLogout: () -> Unit
) {
    var selectedVehicle by remember { mutableStateOf("All") }
    var complaintText by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Header("Hello, $name", "Customer dashboard", onLogout)

        Text("Choose vehicle", fontWeight = FontWeight.Bold)
        Row {
            listOf("All", "Bike", "Car", "Van").forEach {
                FilterChip(
                    selected = selectedVehicle == it,
                    onClick = { selectedVehicle = it },
                    label = { Text(it) }
                )
                Spacer(Modifier.width(4.dp))
            }
        }

        Text("Available fixed routes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val shownRoutes = routes.filter {
            selectedVehicle == "All" || it.vehicle == selectedVehicle
        }

        if (shownRoutes.isEmpty()) {
            Text("No routes available. Please check later.")
        }

        shownRoutes.forEach { route ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(
                    Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("${route.from} → ${route.to}", fontWeight = FontWeight.Bold)
                    Text("${route.vehicle} • ${route.seat}")
                    Text("Fixed fare: PKR ${route.fare.toLong()}")
                    Button(
                        onClick = { onBook(route) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Book this option")
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        Text("My bookings", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        bookings.forEach { booking ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(
                    Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${booking.from} → ${booking.to}", fontWeight = FontWeight.Bold)
                    Text("${booking.vehicle} • ${booking.seat}")
                    Text("Fare: PKR ${booking.fare.toLong()}")
                    Text("Status: ${booking.status.uppercase()}", color = Blue)

                    if (booking.status == "accepted" || booking.status == "completed") {
                        Text("Driver: ${booking.driverName}")
                        Text("Driver phone: ${booking.driverPhone}")
                    }

                    if (booking.status == "completed" && booking.rating == 0L) {
                        Text("Rate driver")
                        Row {
                            (1L..5L).forEach { star ->
                                TextButton(onClick = { onRate(booking, star) }) {
                                    Text("★$star")
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        complaintText,
                        { complaintText = it },
                        label = { Text("Complaint details") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            if (complaintText.isNotBlank()) {
                                onComplaint(booking, complaintText)
                                complaintText = ""
                            }
                        }
                    ) {
                        Text("Submit complaint")
                    }
                }
            }
        }

        if (message.isNotBlank()) Text(message, color = Blue)
    }
}

@Composable
private fun DriverPage(
    name: String,
    phone: String,
    bookings: List<BookingItem>,
    message: String,
    onStatus: (String) -> Unit,
    onAccept: (BookingItem) -> Unit,
    onComplete: (BookingItem) -> Unit,
    onComplaint: (BookingItem, String) -> Unit,
    onLogout: () -> Unit
) {
    var complaintText by remember { mutableStateOf("") }
    val uid = auth.currentUser?.uid ?: ""

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Header("Driver: $name", phone, onLogout)

        Text("VERIFIED DRIVER", color = Red, fontWeight = FontWeight.ExtraBold)
        Text("Availability", fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Available", "Offline").forEach {
                Button(onClick = { onStatus(it) }) {
                    Text(it)
                }
            }
        }

        Text("New booking requests", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        bookings.filter { it.status == "pending" }.forEach { booking ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp)) {
                    Text("${booking.from} → ${booking.to}", fontWeight = FontWeight.Bold)
                    Text("${booking.vehicle} • ${booking.seat}")
                    Text("Fare: PKR ${booking.fare.toLong()}")
                    Button(onClick = { onAccept(booking) }) {
                        Text("Accept booking")
                    }
                }
            }
        }

        Text("My active rides", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        bookings.filter {
            it.driverId == uid && it.status == "accepted"
        }.forEach { booking ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp)) {
                    Text("${booking.from} → ${booking.to}")
                    Text("Customer: ${booking.customerName}")
                    Text("Customer phone: ${booking.customerPhone}")
                    Text("Fare: PKR ${booking.fare.toLong()}")
                    Button(onClick = { onComplete(booking) }) {
                        Text("Mark ride completed")
                    }

                    OutlinedTextField(
                        complaintText,
                        { complaintText = it },
                        label = { Text("Complaint about customer") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            if (complaintText.isNotBlank()) {
                                onComplaint(booking, complaintText)
                                complaintText = ""
                            }
                        }
                    ) {
                        Text("Submit complaint")
                    }
                }
            }
        }

        if (message.isNotBlank()) Text(message, color = Blue)
    }
}

@Composable
private fun AdminPage(
    drivers: List<DriverItem>,
    bookings: List<BookingItem>,
    routes: List<RouteItem>,
    message: String,
    onApprove: (DriverItem) -> Unit,
    onReject: (DriverItem) -> Unit,
    onSuspend: (DriverItem) -> Unit,
    onAddRoute: (String, String, String, String, Double) -> Unit,
    onDeleteRoute: (RouteItem) -> Unit,
    onResolveComplaint: (String) -> Unit,
    onLogout: () -> Unit
) {
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("Car") }
    var seat by remember { mutableStateOf("Full vehicle") }
    var fare by remember { mutableStateOf("") }
    var complaintItems by remember { mutableStateOf(emptyList<Pair<String, String>>()) }

    DisposableEffect(Unit) {
        val reg = db.collection("complaints")
            .whereEqualTo("status", "open")
            .addSnapshotListener { snap, _ ->
                complaintItems = snap?.documents?.map {
                    it.id to (it.getString("details") ?: "Complaint")
                } ?: emptyList()
            }
        onDispose { reg.remove() }
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Header("OWNER ADMIN PANEL", "Traveling Pakistan", onLogout)

        Text("Pending driver applications", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        if (drivers.isEmpty()) Text("No pending driver applications.")

        drivers.forEach { driver ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp)) {
                    Text(driver.name, fontWeight = FontWeight.Bold)
                    Text("Phone: ${driver.phone}")
                    Text("Vehicle: ${driver.vehicle}")
                    Text("Status: ${driver.driverStatus}")
                    Row {
                        Button(onClick = { onApprove(driver) }) {
                            Text("Approve")
                        }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { onReject(driver) }) {
                            Text("Reject")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        Text("Add fixed route and fare", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            from, { from = it },
            label = { Text("From city") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            to, { to = it },
            label = { Text("To city") },
            modifier = Modifier.fillMaxWidth()
        )

        Text("Vehicle")
        Row {
            listOf("Bike", "Car", "Van").forEach {
                FilterChip(
                    selected = vehicle == it,
                    onClick = {
                        vehicle = it
                        seat = if (it == "Bike") "Bike" else "Full vehicle"
                    },
                    label = { Text(it) }
                )
            }
        }

        if (vehicle != "Bike") {
            Text("Seat option")
            Row {
                listOf("Front seat", "Back seat", "Full vehicle").forEach {
                    FilterChip(
                        selected = seat == it,
                        onClick = { seat = it },
                        label = { Text(it) }
                    )
                }
            }
        }

        OutlinedTextField(
            fare, { fare = it },
            label = { Text("Fixed fare in PKR") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val amount = fare.toDoubleOrNull()
                if (from.isNotBlank() && to.isNotBlank() && amount != null && amount > 0) {
                    onAddRoute(from.trim(), to.trim(), vehicle, seat, amount)
                    from = ""
                    to = ""
                    fare = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save route and fare")
        }

        Text("Current routes", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        routes.forEach { route ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text("${route.from} → ${route.to}")
                    Text("${route.vehicle} / ${route.seat}")
                    Text("PKR ${route.fare.toLong()}")
                    TextButton(onClick = { onDeleteRoute(route) }) {
                        Text("Delete route", color = Red)
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        Text("Booking overview", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Total bookings: ${bookings.size}")

        bookings.forEach { booking ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text("${booking.from} → ${booking.to}", fontWeight = FontWeight.Bold)
                    Text("${booking.vehicle} • PKR ${booking.fare.toLong()}")
                    Text("Status: ${booking.status}")
                    Text("Customer: ${booking.customerName}")
                    if (booking.driverName.isNotBlank()) {
                        Text("Driver: ${booking.driverName}")
                    }
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        Text("Open complaints", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        if (complaintItems.isEmpty()) Text("No open complaints.")

        complaintItems.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text(item.second)
                    Button(onClick = { onResolveComplaint(item.first) }) {
                        Text("Mark resolved")
                    }
                }
            }
        }

        Text("Driver management", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        drivers.forEach { driver ->
            Text("${driver.name} • ${driver.status}")
            OutlinedButton(onClick = { onSuspend(driver) }) {
                Text("Suspend driver")
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = Blue)
        }
    }
}

@Composable
private fun Header(
    title: String,
    subtitle: String,
    onLogout: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Navy, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        TextButton(onClick = onLogout) {
            Text("Logout")
        }
    }
    Spacer(Modifier.height(14.dp))
}
