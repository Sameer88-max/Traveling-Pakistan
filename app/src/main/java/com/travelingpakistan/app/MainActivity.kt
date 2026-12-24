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
import com.google.firebase.firestore.Query

private val Blue = Color(0xFF245FE5)
private val Navy = Color(0xFF101A35)
private val db get() = FirebaseFirestore.getInstance()
private val auth get() = FirebaseAuth.getInstance()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TravelingPakistanApp() }
    }
}

private data class Ride(
    val id: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val vehicle: String,
    val pickup: String,
    val destination: String,
    val seat: String,
    val fare: Double,
    val status: String,
    val driverId: String,
    val driverName: String,
    val driverPhone: String,
    val rejectedDrivers: List<String>,
    val rating: Long
)

private fun com.google.firebase.firestore.DocumentSnapshot.asRide(): Ride? = try {
    Ride(
        id = id,
        customerId = getString("customerId") ?: "",
        customerName = getString("customerName") ?: "Customer",
        customerPhone = getString("customerPhone") ?: "",
        vehicle = getString("vehicle") ?: "Bike",
        pickup = getString("pickup") ?: "",
        destination = getString("destination") ?: "",
        seat = getString("seat") ?: "Bike",
        fare = getDouble("fare") ?: 0.0,
        status = getString("status") ?: "pending",
        driverId = getString("driverId") ?: "",
        driverName = getString("driverName") ?: "",
        driverPhone = getString("driverPhone") ?: "",
        rejectedDrivers = get("rejectedDrivers") as? List<String> ?: emptyList(),
        rating = getLong("rating") ?: 0L
    )
} catch (_: Exception) { null }

@Composable
private fun TravelingPakistanApp() {
    var screen by remember { mutableStateOf("auth") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("customer") }
    var message by remember { mutableStateOf("") }
    var rides by remember { mutableStateOf(emptyList<Ride>()) }
    var commission by remember { mutableStateOf("10") }
    var registration by remember { mutableStateOf<ListenerRegistration?>(null) }
    val uid = auth.currentUser?.uid

    fun loadProfile() {
        val id = auth.currentUser?.uid ?: return
        db.collection("users").document(id).get()
            .addOnSuccessListener { doc ->
                role = doc.getString("role") ?: "customer"
                name = doc.getString("name") ?: "User"
                phone = doc.getString("phone") ?: ""
                screen = when (role) {
                    "driver" -> "driver"
                    "admin" -> "admin"
                    else -> "customer"
                }
            }
            .addOnFailureListener { message = it.localizedMessage ?: "Profile error" }
    }

    DisposableEffect(screen, uid) {
        registration?.remove()
        val id = auth.currentUser?.uid
        registration = when (screen) {
            "customer" -> if (id != null) db.collection("bookings")
                .whereEqualTo("customerId", id)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) message = error.localizedMessage ?: "Could not load bookings"
                    rides = snapshot?.documents?.mapNotNull { it.asRide() } ?: emptyList()
                } else null

            "driver" -> if (id != null) db.collection("bookings")
                .whereEqualTo("status", "pending")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) message = error.localizedMessage ?: "Could not load requests"
                    val pending = snapshot?.documents?.mapNotNull { it.asRide() } ?: emptyList()
                    db.collection("bookings").whereEqualTo("driverId", id)
                        .addSnapshotListener { mine, _ ->
                            val accepted = mine?.documents?.mapNotNull { it.asRide() } ?: emptyList()
                            rides = (pending + accepted).distinctBy { it.id }
                        }
                } else null

            "admin" -> db.collection("bookings").addSnapshotListener { snapshot, error ->
                if (error != null) message = error.localizedMessage ?: "Could not load bookings"
                rides = snapshot?.documents?.mapNotNull { it.asRide() } ?: emptyList()
            }
            else -> null
        }
        onDispose { registration?.remove(); registration = null }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Color(0xFFF3F6FC))) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFFF3F6FC)) {
            when (screen) {
                "auth" -> AuthPage(
                    message = message,
                    onLogin = { email, pass ->
                        auth.signInWithEmailAndPassword(email.trim(), pass)
                            .addOnSuccessListener { loadProfile() }
                            .addOnFailureListener { message = it.localizedMessage ?: "Login failed" }
                    },
                    onRegister = { fullName, mobile, email, pass, selectedRole ->
                        auth.createUserWithEmailAndPassword(email.trim(), pass)
                            .addOnSuccessListener { result ->
                                val data = mapOf(
                                    "uid" to result.user!!.uid,
                                    "name" to fullName.trim(),
                                    "phone" to mobile.trim(),
                                    "email" to email.trim(),
                                    "role" to selectedRole,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                                db.collection("users").document(result.user!!.uid).set(data)
                                    .addOnSuccessListener { loadProfile() }
                                    .addOnFailureListener { message = it.localizedMessage ?: "Profile save failed" }
                            }
                            .addOnFailureListener { message = it.localizedMessage ?: "Registration failed" }
                    }
                )
                "customer" -> CustomerPage(
                    name = name, rides = rides, message = message,
                    onBook = { vehicle, pickup, destination, seat, fare ->
                        val user = auth.currentUser ?: return@CustomerPage
                        val data = hashMapOf<String, Any>(
                            "customerId" to user.uid,
                            "customerName" to name,
                            "customerPhone" to phone,
                            "vehicle" to vehicle,
                            "pickup" to pickup,
                            "destination" to destination,
                            "seat" to seat,
                            "fare" to fare,
                            "status" to "pending",
                            "driverId" to "",
                            "driverName" to "",
                            "driverPhone" to "",
                            "rejectedDrivers" to emptyList<String>(),
                            "rating" to 0L,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        db.collection("bookings").add(data)
                            .addOnSuccessListener { message = "Booking request sent." }
                            .addOnFailureListener { message = it.localizedMessage ?: "Booking failed" }
                    },
                    onRate = { ride, stars ->
                        db.collection("bookings").document(ride)
                            .update("rating", stars, "ratedAt", FieldValue.serverTimestamp())
                    },
                    onLogout = { auth.signOut(); screen = "auth"; message = "" }
                )
                "driver" -> DriverPage(
                    name = name, phone = phone, rides = rides, message = message,
                    onAccept = { ride ->
                        val user = auth.currentUser ?: return@DriverPage
                        db.runTransaction { transaction ->
                            val ref = db.collection("bookings").document(ride.id)
                            val doc = transaction.get(ref)
                            check(doc.getString("status") == "pending") { "This ride was already accepted." }
                            transaction.update(ref, mapOf(
                                "status" to "accepted",
                                "driverId" to user.uid,
                                "driverName" to name,
                                "driverPhone" to phone,
                                "acceptedAt" to FieldValue.serverTimestamp()
                            ))
                        }.addOnFailureListener { message = it.localizedMessage ?: "Accept failed" }
                    },
                    onReject = { ride ->
                        val id = auth.currentUser?.uid ?: return@DriverPage
                        db.collection("bookings").document(ride.id)
                            .update("rejectedDrivers", FieldValue.arrayUnion(id))
                            .addOnFailureListener { message = it.localizedMessage ?: "Reject failed" }
                    },
                    onComplete = { ride ->
                        db.collection("bookings").document(ride.id)
                            .update("status", "completed", "completedAt", FieldValue.serverTimestamp())
                    },
                    onLogout = { auth.signOut(); screen = "auth"; message = "" }
                )
                "admin" -> AdminPage(
                    rides = rides, commission = commission, message = message,
                    onCommission = { commission = it },
                    onSave = {
                        val value = commission.toDoubleOrNull()
                        if (value == null || value !in 0.0..50.0) message = "Commission must be 0–50%."
                        else db.collection("appSettings").document("main")
                            .set(mapOf("commissionPercent" to value))
                            .addOnSuccessListener { message = "Commission saved." }
                            .addOnFailureListener { message = it.localizedMessage ?: "Save failed" }
                    },
                    onLogout = { auth.signOut(); screen = "auth"; message = "" }
                )
            }
        }
    }
}

@Composable
private fun AuthPage(
    message: String,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, String) -> Unit
) {
    var isRegister by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("customer") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("TRAVELING", color = Blue, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("PAKISTAN", color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp)
        Text("Your journey, your Pakistan.")
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isRegister) "Create account" else "Welcome back", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (isRegister) {
                    OutlinedTextField(fullName, { fullName = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(mobile, { mobile = it }, label = { Text("Mobile number") }, modifier = Modifier.fillMaxWidth())
                    Text("Account type")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selectedRole == "customer", { selectedRole = "customer" }, label = { Text("Customer") })
                        FilterChip(selectedRole == "driver", { selectedRole = "driver" }, label = { Text("Driver") })
                    }
                }
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (email.isBlank() || pass.length < 6) return@Button
                        if (isRegister) {
                            if (fullName.isBlank() || mobile.isBlank()) return@Button
                            onRegister(fullName, mobile, email, pass, selectedRole)
                        } else onLogin(email, pass)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isRegister) "Register" else "Login") }
                TextButton(onClick = { isRegister = !isRegister }) {
                    Text(if (isRegister) "Already have an account? Login" else "Create new account")
                }
                if (message.isNotBlank()) Text(message, color = Color(0xFFB42318))
            }
        }
    }
}

@Composable
private fun CustomerPage(
    name: String,
    rides: List<Ride>,
    message: String,
    onBook: (String, String, String, String, Double) -> Unit,
    onRate: (String, Long) -> Unit,
    onLogout: () -> Unit
) {
    var vehicle by remember { mutableStateOf("Bike") }
    var pickup by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var seat by remember { mutableStateOf("Bike") }
    var fare by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TopHeader("Hello, $name", "Customer dashboard", onLogout)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Book your ride", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Bike", "Car", "Van").forEach { item ->
                        FilterChip(vehicle == item, {
                            vehicle = item
                            seat = if (item == "Bike") "Bike" else "Full vehicle"
                        }, label = { Text(item) })
                    }
                }
                OutlinedTextField(pickup, { pickup = it }, label = { Text("Pickup complete address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(destination, { destination = it }, label = { Text("Destination complete address") }, modifier = Modifier.fillMaxWidth())
                if (vehicle != "Bike") {
                    Text("Choose seat")
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf("Front seat", "Back seat", "Full vehicle").forEach {
                            FilterChip(seat == it, { seat = it }, label = { Text(it, fontSize = 10.sp) })
                        }
                    }
                }
                OutlinedTextField(fare, { fare = it }, label = { Text("Agreed fare (PKR)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val amount = fare.toDoubleOrNull()
                    if (pickup.isNotBlank() && destination.isNotBlank() && amount != null && amount > 0) {
                        onBook(vehicle, pickup.trim(), destination.trim(), seat, amount)
                        pickup = ""; destination = ""; fare = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Find a driver") }
                if (message.isNotBlank()) Text(message, color = Blue)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("My bookings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (rides.isEmpty()) Text("No bookings yet.")
        rides.forEach { ride ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${ride.vehicle} • ${ride.seat}", fontWeight = FontWeight.Bold)
                    Text("From: ${ride.pickup}")
                    Text("To: ${ride.destination}")
                    Text("Fare: PKR ${ride.fare.toLong()}")
                    Text("Status: ${ride.status.uppercase()}", color = Blue, fontWeight = FontWeight.Bold)
                    if (ride.status == "accepted") {
                        Text("Driver: ${ride.driverName}")
                        Text("Driver phone: ${ride.driverPhone}", color = Color(0xFF087443), fontWeight = FontWeight.Bold)
                    }
                    if (ride.status == "completed" && ride.rating == 0L) {
                        Text("Rate your driver")
                        Row { (1L..5L).forEach { star ->
                            TextButton(onClick = { onRate(ride.id, star) }) { Text("★$star") }
                        } }
                    } else if (ride.rating > 0) Text("Rating: ${ride.rating}/5")
                }
            }
        }
    }
}

@Composable
private fun DriverPage(
    name: String,
    phone: String,
    rides: List<Ride>,
    message: String,
    onAccept: (Ride) -> Unit,
    onReject: (Ride) -> Unit,
    onComplete: (Ride) -> Unit,
    onLogout: () -> Unit
) {
    val myId = auth.currentUser?.uid ?: ""
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TopHeader("Driver: $name", phone, onLogout)
        if (message.isNotBlank()) Text(message, color = Blue)
        Text("New requests", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val available = rides.filter { it.status == "pending" && myId !in it.rejectedDrivers }
        if (available.isEmpty()) Text("No new requests.")
        available.forEach { ride ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${ride.vehicle} • ${ride.seat}", fontWeight = FontWeight.Bold)
                    Text("Customer: ${ride.customerName}")
                    Text("Pickup: ${ride.pickup}")
                    Text("Destination: ${ride.destination}")
                    Text("Fare: PKR ${ride.fare.toLong()}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onAccept(ride) }) { Text("Agree") }
                        OutlinedButton(onClick = { onReject(ride) }) { Text("Reject") }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("My accepted rides", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        rides.filter { it.driverId == myId && it.status == "accepted" }.forEach { ride ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("${ride.vehicle} • PKR ${ride.fare.toLong()}", fontWeight = FontWeight.Bold)
                    Text("Customer: ${ride.customerName}")
                    Text("Customer phone: ${ride.customerPhone}")
                    Text("Pickup: ${ride.pickup}")
                    Text("Destination: ${ride.destination}")
                    Button(onClick = { onComplete(ride) }) { Text("Mark completed") }
                }
            }
        }
    }
}

@Composable
private fun AdminPage(
    rides: List<Ride>,
    commission: String,
    message: String,
    onCommission: (String) -> Unit,
    onSave: () -> Unit,
    onLogout: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TopHeader("Owner Admin Panel", "Booking overview and settings", onLogout)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Commission control", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(commission, onCommission, label = { Text("Commission percent (0–50)") })
                Button(onClick = onSave) { Text("Save commission") }
                if (message.isNotBlank()) Text(message, color = Blue)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Total bookings: ${rides.size}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        rides.forEach { ride ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${ride.vehicle} • ${ride.status}", fontWeight = FontWeight.Bold)
                    Text("${ride.pickup} → ${ride.destination}")
                    Text("Fare: PKR ${ride.fare.toLong()}")
                    Text("Customer: ${ride.customerName}")
                    if (ride.driverName.isNotBlank()) Text("Driver: ${ride.driverName}")
                }
            }
        }
    }
}

@Composable
private fun TopHeader(title: String, subtitle: String, onLogout: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Navy)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        TextButton(onClick = onLogout) { Text("Logout") }
    }
    Spacer(Modifier.height(13.dp))
}
