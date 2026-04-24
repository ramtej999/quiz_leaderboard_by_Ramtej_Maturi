Quiz Leaderboard System

This project is a Java based backend application that builds a leaderboard by collecting data from an external API.

Problem Statement

The system simulates a quiz competition where multiple participants receive scores in different rounds. The API provides data for these rounds, but the data is not clean or consistent.

When we call the API multiple times, it returns:
Duplicate events
Same participant and round appearing multiple times
Different scores for the same participant and round in different API responses

Because of this, we cannot simply add all scores directly. If we do that, the final result will be incorrect.

Objective

The goal of this project is to correctly process this inconsistent data and generate an accurate leaderboard.

We must:
Call the API exactly 10 times using poll values from 0 to 9
Maintain a delay between each API call
Collect all responses
Handle duplicate and inconsistent data properly
Calculate total scores for each participant
Sort participants based on total score in descending order
Submit the final leaderboard to the API

Key Challenge

The main challenge is handling duplicate data.

The same round and participant can appear multiple times with different scores. This happens because the system sending data is eventually consistent, meaning it may send corrected or updated values later.

Correct Approach

Instead of taking the first or last occurrence, we take the maximum score for each combination of roundId and participant.

Reason:
If the API sends updated data later, the updated score will be higher and more accurate.

Steps Followed

Step 1
Poll the API from poll 0 to poll 9

Step 2
For each response, extract events

Step 3
Store scores using a unique key made of roundId and participant

Step 4
If the same key appears again, keep only the highest score

Step 5
After collecting all data, sum scores per participant

Step 6
Sort the leaderboard in descending order

Step 7
Submit the result to the API

Output

The final output shows:
Leaderboard with participants and their total scores
Total score of all participants
Submission response from the API

Important Note

The program must be run only once with a fresh registration number. Running it multiple times increases the API call count and may cause the submission to be rejected even if the logic is correct.

Conclusion

This project demonstrates how to handle real world backend problems such as duplicate data, inconsistent API responses, and data aggregation. It also highlights the importance of understanding data consistency instead of relying only on simple logic.
