**Jude Addison 2612909**

# Budgeteer

## Generative AI Statement

I acknowledge use of Claude https://claude.ai, to help complete the assessment, including generating and debugging code, giving technical suggestions.

My AI prompts/instructions are in ai-logs/


## Tool Review

Budgeteer was made using Android Studio, with testing using it’s emulator. 55 unit tests passed, GitHub tracked each stage of the app creation, and the app’s icons come from Google's material symbols.

I used Android studio's database inspector to debug and check what `Room` was saving, this gave live updates while the app ran



When working with Claude, i created a CLAUDE.md file to follow constraints, and I reviewed each change made with it thoroughly so i could understand what was happening.

The AI was wrong in multiple ways where i had to take control, the currency dropdown was virtually unusable in landscape mode since the keyboard overlapped the options, the AI tried to argue that it was correct and was normal on landscape, i had to replace this with a full screen selector.

I also asked the AI for 5 keyboards fixes, it only made 1 so i had to make the other fixes manually

The AI tried to make the app overly complicated beyond my knowledge, using advanced flow operators, so i made the design choice to scale down the scope of the app, since i didn't want to create functions that i didn't understand or document properly, while still keeping the core functions i wanted.
