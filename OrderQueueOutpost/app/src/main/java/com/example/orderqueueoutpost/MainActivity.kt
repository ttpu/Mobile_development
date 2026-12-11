package com.example.orderqueueoutpost

import android.animation.ObjectAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

class MainActivity : Activity() {
    private val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val orderChannel = Channel<Int>(capacity = QUEUE_CAPACITY)
    private val overflowOrders = ArrayDeque<Int>()
    private val allOrders = (1..50).toList()

    private lateinit var descriptionText: TextView
    private lateinit var queueInfo: View
    private lateinit var queueCountText: TextView
    private lateinit var percentText: TextView
    private lateinit var progressTrack: FrameLayout
    private lateinit var progressFill: View
    private lateinit var overflowText: TextView
    private lateinit var processedText: TextView
    private lateinit var actionButton: Button

    private var producerJob: Job? = null
    private var consumerJob: Job? = null
    private var queuedCount = 0
    private var processedCount = 0
    private var isRunning = false
    private var producerFinished = false
    private var overflowAnimator: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        descriptionText = findViewById(R.id.descriptionText)
        queueInfo = findViewById(R.id.queueInfo)
        queueCountText = findViewById(R.id.queueCountText)
        percentText = findViewById(R.id.percentText)
        progressTrack = findViewById(R.id.progressTrack)
        progressFill = findViewById(R.id.progressFill)
        overflowText = findViewById(R.id.overflowText)
        processedText = findViewById(R.id.processedText)
        actionButton = findViewById(R.id.actionButton)

        actionButton.setOnClickListener {
            if (isRunning) pauseProcessing() else startProcessing()
        }
        renderQueue()
    }

    private fun startProcessing() {
        isRunning = true
        descriptionText.text = "Orders are being processed in real time"
        actionButton.text = "Ⅱ  Pause"
        actionButton.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(225, 232, 229))
        actionButton.setTextColor(Color.rgb(48, 62, 56))

        if (producerJob == null && !producerFinished) {
            producerJob = screenScope.launch {
                for (orderId in allOrders) {
                    delay(PRODUCER_DELAY_MS)
                    val sent = orderChannel.trySend(orderId).isSuccess
                    if (!sent) overflowOrders.addLast(orderId)
                    queuedCount++
                    renderQueue()
                }
                producerFinished = true
                producerJob = null
                if (!isRunning) descriptionText.text = "All 50 orders have been sent"
            }
        }

        if (consumerJob == null) {
            consumerJob = screenScope.launch {
                try {
                    while (isActive) {
                        // Wait before receiving so Pause never removes an unprocessed order.
                        delay(Random.nextLong(CONSUMER_MIN_DELAY_MS, CONSUMER_MAX_DELAY_MS))
                        orderChannel.receive()
                        processedCount++
                        queuedCount = (queuedCount - 1).coerceAtLeast(0)

                        // Keep FIFO order when the 25-slot channel has overflowed.
                        if (overflowOrders.isNotEmpty()) {
                            val nextOrder = overflowOrders.removeFirst()
                            val result = orderChannel.trySend(nextOrder)
                            if (result.isFailure) overflowOrders.addFirst(nextOrder)
                        }
                        renderQueue()
                        if (queuedCount == 0 && producerJob == null) {
                            descriptionText.text = "All orders processed successfully"
                        }
                    }
                } catch (_: CancellationException) {
                    // Expected when the user presses Pause.
                } finally {
                    consumerJob = null
                }
            }
        }
        revealQueue()
        renderQueue()
    }

    private fun pauseProcessing() {
        isRunning = false
        consumerJob?.cancel()
        descriptionText.text = "Processing paused — producer is still adding orders"
        actionButton.text = "▶  Start"
        actionButton.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(36, 184, 138))
        actionButton.setTextColor(Color.WHITE)
        renderQueue()
    }

    private fun revealQueue() {
        queueInfo.visibility = View.VISIBLE
        progressTrack.visibility = View.VISIBLE
        processedText.visibility = View.VISIBLE
    }

    private fun renderQueue() {
        if (!::queueCountText.isInitialized) return
        val percentage = (queuedCount * 100.0 / QUEUE_CAPACITY).toInt()
        queueCountText.text = "Queue: $queuedCount/$QUEUE_CAPACITY"
        percentText.text = "$percentage%"
        processedText.text = "Processed: $processedCount / ${allOrders.size}"

        val color = when {
            percentage <= 33 -> Color.rgb(39, 183, 131)
            percentage <= 66 -> Color.rgb(242, 184, 63)
            else -> Color.rgb(220, 55, 78)
        }
        val params = progressFill.layoutParams
        val trackWidth = progressTrack.width
        if (trackWidth > 0) {
            params.width = (trackWidth * (percentage.coerceAtMost(100) / 100f)).toInt().coerceAtLeast(if (queuedCount > 0) 3 else 0)
            progressFill.layoutParams = params
        } else {
            progressFill.post { renderQueue() }
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f
            setColor(color)
        }
        progressFill.background = fill

        val overflow = queuedCount >= QUEUE_CAPACITY
        overflowText.visibility = if (overflow) View.VISIBLE else View.GONE
        if (overflow && overflowAnimator == null) {
            overflowAnimator = ObjectAnimator.ofFloat(overflowText, View.ALPHA, 1f, 0.35f).apply {
                duration = 550
                repeatMode = ObjectAnimator.REVERSE
                repeatCount = ObjectAnimator.INFINITE
                interpolator = LinearInterpolator()
                start()
            }
        } else if (!overflow) {
            overflowAnimator?.cancel()
            overflowAnimator = null
            overflowText.alpha = 1f
        }
    }

    override fun onDestroy() {
        overflowAnimator?.cancel()
        screenScope.coroutineContext[Job]?.cancel()
        orderChannel.close()
        super.onDestroy()
    }

    companion object {
        private const val QUEUE_CAPACITY = 25
        private const val PRODUCER_DELAY_MS = 250L
        private const val CONSUMER_MIN_DELAY_MS = 100L
        private const val CONSUMER_MAX_DELAY_MS = 250L
    }
}
