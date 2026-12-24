
package com.travelingpakistan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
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
import com.google.firebase.firestore.FirebaseFirestore

private val Blue = Color(0xFF2864E8)
private val Navy = Color(0xFF101A35)

private fun getAuth(): FirebaseAuth? =
    runCatching { FirebaseAuth.getInstance() }.getOrNull()

private fun getDatabase(): FirebaseFirestore? =
    runCatching { FirebaseFirestore.getInstance() }.getOrNull()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TravelingPakistanApp()
        }
    }
}

@Composable
fun TravelingPakistanApp() {

    val auth = remember { getAuth() }
    val db = remember { getDatabase() }

    var page by remember {
        mutableStateOf(
            if (auth?.currentUser == null) "login"
            else "loading"
        )
    }

    var role by remember { mutableStateOf("customer") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val user = auth?.currentUser
        if (user != null && db != null) {
            db.collection("users").document(user.uid).get()
                .addOnSuccessListener {
                    role = it.getString("role") ?: "customer"
                    page = if (role == "driver") "driver" else "home"
                }
                .addOnFailureListener {
                    page = "login"
                    auth.signOut()
                }
        } else {
            page = "login"
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue,
            background = Color(0xFFF3F6FC)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            Spacer(Modifier.height(20.dp))

            Text(
                "TRAVELING PAKISTAN",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Navy
            )

            Text("Your Journey, Your Choice")

            when (page) {

                "loading" -> {
                    CircularProgressIndicator()
                    Text("Loading account...")
                }

                "login", "register" -> {

                    val registering = page == "register"

                    Text(
                        if (registering) "Create Account"
                        else "Welcome Back",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (registering) {

                        OutlinedTextField(
                            name,
                            { name = it },
                            label = { Text("Full Name") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            phone,
                            { phone = it },
                            label = { Text("Mobile Number") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Select Account Type")

                        Row {
                            FilterChip(
                                selected = role == "customer",
                                onClick = { role = "customer" },
                                label = { Text("Customer") }
                            )

                            Spacer(Modifier.width(10.dp))

                            FilterChip(
                                selected = role == "driver",
                                onClick = { role = "driver" },
                                label = { Text("Driver") }
                            )
                        }
                    }

                    OutlinedTextField(
                        email,
                        { email = it },
                        label = { Text("Email Address") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        password,
                        { password = it },
                        label = { Text("Password") },
                        visualTransformation =
                            PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (message.isNotBlank()) {
                        Text(message, color = Color.Red)
                    }

                    Button(
                        onClick = {

                            if (auth == null || db == null) {
                                message = "Firebase setup required."
                                return@Button
                            }

                            if (email.isBlank() ||
                                password.length < 6) {
                                message =
                                    "Enter valid email and password (6+ characters)."
                                return@Button
                            }

                            if (registering &&
                                (name.isBlank() || phone.isBlank())) {
                                message =
                                    "Name and mobile number required."
                                return@Button
                            }

                            busy = true
                            message = ""

                            if (registering) {

                                auth.createUserWithEmailAndPassword(
                                    email.trim(),
                                    password
                                ).addOnSuccessListener { result ->

                                    val data = hashMapOf(
                                        "uid" to result.user!!.uid,
                                        "name" to name.trim(),
                                        "phone" to phone.trim(),
                                        "email" to email.trim(),
                                        "role" to role,
                                        "createdAt" to
                                            System.currentTimeMillis()
                                    )

                                    db.collection("users")
                                        .document(result.user!!.uid)
                                        .set(data)
                                        .addOnSuccessListener {
                                            page =
                                                if (role == "driver")
                                                    "driver"
                                                else "home"
                                            busy = false
                                        }
                                        .addOnFailureListener {
                                            message = it.message ?: "Profile save failed"
                                            busy = false
                                        }

                                }.addOnFailureListener {
                                    message = it.message ?: "Registration failed"
                                    busy = false
                                }

                            } else {

                                auth.signInWithEmailAndPassword(
                                    email.trim(),
                                    password
                                ).addOnSuccessListener { result ->

                                    db.collection("users")
                                        .document(result.user!!.uid)
                                        .get()
                                        .addOnSuccessListener { doc ->

                                            role = doc.getString("role")
                                                ?: "customer"

                                            page =
                                                if (role == "driver")
                                                    "driver"
                                                else "home"

                                            busy = false
                                        }
                                        .addOnFailureListener {
                                            message = it.message ?: "Profile not found"
                                            busy = false
                                        }

                                }.addOnFailureListener {
                                    message = it.message ?: "Login failed"
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            if (busy) "Please wait..."
                            else if (registering) "Register"
                            else "Login"
                        )
                    }

                    Text(
                        if (registering)
                            "Already have an account? Login"
                        else "New customer or driver? Register",
                        color = Blue,
                        modifier = Modifier.clickable {
                            message = ""
                            page =
                                if (registering) "login"
                                else "register"
                        }
                    )
                }

                "home" -> {

                    Text(
                        "Customer Dashboard",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text("Where would you like to travel?")

                    listOf("Bike", "Car", "Van").forEach {
                        Button(
                            onClick = { page = "booking:$it" },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Book $it")
                        }
                    }

                    Button(
                        onClick = { page = "history" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Booking History")
                    }

                    LogoutButton {
                        auth?.signOut()
                        page = "login"
                    }
                }

                "driver" -> {

                    Text(
                        "Driver Dashboard",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text("Welcome, Driver!")

                    Text("Your booking requests will appear here.")

                    Button(
                        onClick = { page = "requests" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Booking Requests")
                    }

                    LogoutButton {
                        auth?.signOut()
                        page = "login"
                    }
                }

                "history" -> {
                    Text("Booking History", fontSize = 24.sp)
                    Text("Your bookings will appear here.")
                    Text(
                        "Back",
                        color = Blue,
                        modifier = Modifier.clickable {
                            page = "home"
                        }
                    )
                }

                "requests" -> {
                    Text("Driver Requests", fontSize = 24.sp)
                    Text("Booking request integration is the next module.")
                    Text(
                        "Back",
                        color = Blue,
                        modifier = Modifier.clickable {
                            page = "driver"
                        }
                    )
                }

                else -> {

                    BookingForm(
                        vehicle = page.substringAfter("booking:"),
                        onBack = { page = "home" },
                        onSubmit = { pickup, destination, seat ->

                            val user = auth?.currentUser

                            if (user == null || db == null) {
                                message = "Please login again."
                            } else {

                                val booking = hashMapOf(
                                    "customerId" to user.uid,
                                    "vehicleType" to
                                        page.substringAfter("booking:"),
                                    "pickupAddress" to pickup,
                                    "destinationAddress" to destination,
                                    "seatSelection" to seat,
                                    "status" to "pending",
                                    "createdAt" to
                                        System.currentTimeMillis()
                                )

                                db.collection("bookings")
                                    .add(booking)
                                    .addOnSuccessListener {
                                        message =
                                            "Booking request submitted!"
                                        page = "home"
                                    }
                                    .addOnFailureListener {
                                        message =
                                            it.message ?: "Booking failed"
                                    }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun LogoutButton(onLogout: () -> Unit) {
    Text(
        "Sign Out",
        color = Blue,
        modifier = Modifier
            .clickable { onLogout() }
            .padding(12.dp)
    )
}

@Composable
fun BookingForm(
    vehicle: String,
    onBack: () -> Unit,
    onSubmit: (String, String, String) -> Unit
) {

    var pickup by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var seat by remember { mutableStateOf("Full Vehicle") }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            "$vehicle Booking",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            pickup,
            { pickup = it },
            label = { Text("Pickup Complete Address") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )

        OutlinedTextField(
            destination,
            { destination = it },
            label = { Text("Destination Complete Address") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )

        if (vehicle != "Bike") {

            Text("Select Seats")

            listOf(
                "Front Seat",
                "Back Seat",
                "Full Vehicle"
            ).forEach { option ->

                Row {
                    RadioButton(
                        selected = seat == option,
                        onClick = { seat = option }
                    )
                    Text(option)
                }
            }
        }

        Button(
            onClick = {
                if (pickup.isNotBlank() &&
                    destination.isNotBlank()) {
                    onSubmit(
                        pickup,
                        destination,
                        if (vehicle == "Bike") "Bike Ride" else seat
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Request Booking")
        }

        Text(
            "Back",
            color = Blue,
            modifier = Modifier.clickable { onBack() }
        )
    }
}
